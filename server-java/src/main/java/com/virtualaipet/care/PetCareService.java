package com.virtualaipet.care;

import com.virtualaipet.api.ApiException;
import com.virtualaipet.time.AppClock;
import com.virtualaipet.relationship.RelationshipCoreService;
import com.virtualaipet.relationship.PetPreferenceInsightService;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Deterministic, server-owned daily care state. Touch actions deliberately delegate to the existing touch API. */
@Service
public class PetCareService {
  private static final ConcurrentHashMap<String,Object> CARE_LOCKS = new ConcurrentHashMap<>();
  private final JdbcTemplate jdbc; private final AppClock clock; private final RelationshipCoreService relationships; private final PetPreferenceInsightService preferenceInsights; private final TransactionTemplate transactions;
  public PetCareService(JdbcTemplate jdbc, AppClock clock, RelationshipCoreService relationships, PetPreferenceInsightService preferenceInsights, PlatformTransactionManager transactionManager) { this.jdbc=jdbc; this.clock=clock; this.relationships=relationships; this.preferenceInsights=preferenceInsights; this.transactions=new TransactionTemplate(transactionManager); }
  public record State(String currentNeed,List<String> availableActions,List<String> recommendedActions,LocalDateTime nextRefreshAt,boolean careAvailable,String unavailableReason,OffsetDateTime expectedReturnAt,String returnTimeStatus) {}
  /** Semantic response fields deliberately avoid client asset names. */
  public record Result(String actionType,String resultCode,String reactionCode,String repeatStage,String responseText,String needBefore,String needAfter,String emotionAfter,boolean effective,LocalDateTime cooldownUntil) {}
  private record Pet(long id,String status,String action,String timezone,LocalDateTime stateExpectedEndAt) {}

  @Transactional public State state(String no) { Pet p=pet(no); LocalDateTime now=now(p); if(!availability(p,now).careAvailable()) return view(p,now); ensure(p,now); return view(p,now); }
  public Result act(String no,String requestId,String action) {
    Object lock=CARE_LOCKS.computeIfAbsent(no,k->new Object());
    synchronized(lock){
      // Commit before releasing the JVM lock.  Otherwise the next same-pet
      // request can observe the unique key but not the winner's row yet.
      return transactions.execute(status -> actLocked(no,requestId,action));
    }
  }
  private Result actLocked(String no,String requestId,String action) {
    if(requestId==null||requestId.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST,"照顾动作缺少 requestId");
    Pet p=pet(no); LocalDateTime now=now(p); ensure(p,now);
    Result old=jdbc.query("SELECT action_type,result_code,reaction_code,repeat_stage,response_text,need_before,need_after,emotion_after,effective,cooldown_until FROM pet_care_interaction WHERE pet_id=? AND request_id=?",(rs,n)->new Result(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),rs.getBoolean(9),rs.getTimestamp(10).toLocalDateTime()),p.id,requestId).stream().findFirst().orElse(null); if(old!=null)return old;
    State state=view(p,now); if(!state.careAvailable) throw new ApiException(HttpStatus.CONFLICT,"宠物当前不方便接受照顾");
    action=action==null?"":action.trim(); if(!List.of("FEED","TOUCH_HEAD","TOUCH_CHEEK","PLAY","KEEP_COMPANY").contains(action)) throw new ApiException(HttpStatus.BAD_REQUEST,"不支持的照顾动作");
    String stage=repeatStage(p.id,action,now); int effectiveBefore=dailyEffective(p.id,now); LocalDateTime cooldown=now.plusMinutes(5); boolean sleeping=resting(p); boolean allowed=!(("TIRED".equals(state.currentNeed)||sleeping)&&"PLAY".equals(action));
    boolean saturated="SATURATED".equals(stage); boolean matched=allowed&&!saturated&&state.recommendedActions.contains(action);
    if("FEED".equals(action)&&!"HUNGRY".equals(state.currentNeed)) matched=false;
    String after=matched?"NONE":state.currentNeed; String code=!allowed?"ACTION_NOT_ALLOWED":saturated?"SATURATED":matched?"NEED_MATCHED":"NO_NEED_CHANGE";
    int affinity=touchAffinity(p.id,action); String reaction=reaction(action,code,stage,sleeping,affinity);
    String text=feedback(action,state.currentNeed,stage,sleeping,affinity);
    try { jdbc.update("INSERT INTO pet_care_interaction(pet_id,request_id,action_type,result_code,reaction_code,repeat_stage,response_text,need_before,need_after,emotion_after,effective,cooldown_until,occurred_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",p.id,requestId,action,code,reaction,stage,text,state.currentNeed,after,"CALM",matched,cooldown,now); } catch(DuplicateKeyException e){ return replay(p.id,requestId); }
    if (action.startsWith("TOUCH_") && !"SATURATED".equals(stage)) {
      String region = action.substring(6);
      // The original touch table and preference system remain the source of
      // truth. Care merely decides whether this interaction still has room in
      // today's relationship budget and whether it was effective.
      relationships.touchWithRelationshipEffect(no, requestId, region, "STROKE", 500,
          matched && effectiveBefore < 5);
    }
    if(matched) { jdbc.update("UPDATE pet_care_state SET current_need='NONE',resolved_at=?,cooldown_until=?,updated_at=? WHERE pet_id=?",now,cooldown,now,p.id); if(!action.startsWith("TOUCH_") && effectiveBefore<5) jdbc.update("UPDATE pet_relationship_state SET comfort=LEAST(100,comfort+1),last_meaningful_contact_at=?,version=version+1 WHERE pet_id=?",now,p.id); }
    if (matched && ("PLAY".equals(action) || "KEEP_COMPANY".equals(action))) {
      preferenceInsights.evaluateCarePreference(p.id, action, now);
    }
    return new Result(action,code,reaction,stage,text,state.currentNeed,after,"CALM",matched,cooldown);
  }
  private State view(Pet p,LocalDateTime now){ var availability=availability(p,now); if(!availability.careAvailable())return new State("NONE",List.of(),List.of(),null,false,availability.unavailableReason(),availability.expectedReturnAt(),availability.returnTimeStatus()); String need=jdbc.queryForObject("SELECT current_need FROM pet_care_state WHERE pet_id=?",String.class,p.id); List<String> all="TIRED".equals(need)||resting(p)?List.of("FEED","TOUCH_HEAD","TOUCH_CHEEK","KEEP_COMPANY"):List.of("FEED","TOUCH_HEAD","TOUCH_CHEEK","PLAY","KEEP_COMPANY"); List<String> recommend=switch(need){case "HUNGRY"->List.of("FEED");case "WANTS_PLAY"->List.of("PLAY");case "WANTS_COMPANY"->List.of("KEEP_COMPANY","TOUCH_HEAD","TOUCH_CHEEK");case "TIRED"->List.of("KEEP_COMPANY");default->List.of();}; return new State(need,all,recommend,now.plusHours(3),true,null,null,"NOT_APPLICABLE"); }
  private void ensure(Pet p,LocalDateTime now){ jdbc.update("INSERT IGNORE INTO pet_care_state(pet_id,current_need,next_refresh_at) VALUES (?,'NONE',?)",p.id,now); var row=jdbc.query("SELECT current_need,next_refresh_at FROM pet_care_state WHERE pet_id=? FOR UPDATE",(rs,n)->Map.of("need",rs.getString(1),"next",rs.getTimestamp(2).toLocalDateTime()),p.id).getFirst(); if(!((LocalDateTime)row.get("next")).isAfter(now)) { String need=resting(p)?"TIRED": deterministic(p,now); jdbc.update("UPDATE pet_care_state SET current_need=?,next_refresh_at=?,updated_at=? WHERE pet_id=?",need,now.plusHours(3),now,p.id); } }
  private String deterministic(Pet p,LocalDateTime now){ int v=Math.floorMod((p.id+now.toLocalDate().toEpochDay()*31+now.getHour()/3*7),4); return List.of("HUNGRY","WANTS_PLAY","WANTS_COMPANY","NONE").get(v); }
  private String repeatStage(long petId,String action,LocalDateTime now){ int today=jdbc.queryForObject("SELECT COUNT(*) FROM pet_care_interaction WHERE pet_id=? AND action_type=? AND occurred_at>=?",Integer.class,petId,action,now.toLocalDate().atStartOfDay()); int recent=jdbc.queryForObject("SELECT COUNT(*) FROM pet_care_interaction WHERE pet_id=? AND occurred_at>?",Integer.class,petId,now.minusMinutes(15)); return recent>=3?"SATURATED":today>=2?"FAMILIAR":"FRESH"; }
  private int dailyEffective(long petId,LocalDateTime now){return jdbc.queryForObject("SELECT COUNT(*) FROM pet_care_interaction WHERE pet_id=? AND effective=1 AND occurred_at>=?",Integer.class,petId,now.toLocalDate().atStartOfDay());}
  private Result replay(long petId,String requestId){ return jdbc.query("SELECT action_type,result_code,reaction_code,repeat_stage,response_text,need_before,need_after,emotion_after,effective,cooldown_until FROM pet_care_interaction WHERE pet_id=? AND request_id=?",(rs,n)->new Result(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),rs.getBoolean(9),rs.getTimestamp(10).toLocalDateTime()),petId,requestId).stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.CONFLICT,"照顾动作正在处理，请稍后重试")); }
  private int touchAffinity(long petId,String action){ if(!action.startsWith("TOUCH_"))return 50; String region=action.substring(6); return jdbc.query("SELECT base_affinity+learned_affinity FROM pet_touch_preference WHERE pet_id=? AND region_code=?",(rs,n)->rs.getInt(1),petId,region).stream().findFirst().orElse(50); }
  private String reaction(String action,String code,String stage,boolean sleeping,int affinity){
    if("ACTION_NOT_ALLOWED".equals(code)) return "TIRED";
    if("SATURATED".equals(code)) return "SATURATED";
    if("FEED".equals(action)&&"NO_NEED_CHANGE".equals(code)) return "ALREADY_SATISFIED";
    if(action.startsWith("TOUCH_")&&sleeping) return "SLEEPY";
    if(action.startsWith("TOUCH_")&&affinity<55) return "SENSITIVE";
    return switch(action){case "FEED"->"SATISFIED";case "PLAY"->"PLAYFUL";case "KEEP_COMPANY"->"RELAXED";default->"ENJOYED";};
  }
  private CareAvailabilityResolver.Availability availability(Pet p,LocalDateTime now){return CareAvailabilityResolver.resolve(p.status,p.stateExpectedEndAt,now,zone(p));}
  private boolean resting(Pet p){return "SLEEP".equals(p.action)||"RESTING".equals(p.status)||"PREPARING_OUTING".equals(p.status);}
  private Pet pet(String no){return jdbc.query("SELECT p.id,s.current_status,s.current_action,u.timezone,s.state_expected_end_at FROM pet p JOIN pet_state s ON s.pet_id=p.id JOIN `user` u ON u.id=p.user_id WHERE p.pet_no=? AND p.status=1",(rs,n)->{var expected=rs.getTimestamp(5);return new Pet(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),expected==null?null:expected.toLocalDateTime());},no).stream().findFirst().orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"宠物不存在"));}
  private ZoneId zone(Pet p){return ZoneId.of(p.timezone==null?"Asia/Shanghai":p.timezone);}
  private LocalDateTime now(Pet p){return clock.now(zone(p));}
  private String feedback(String action,String need,String stage,boolean sleeping,int affinity){ if("SATURATED".equals(stage))return "刚才已经陪过我一会儿了，我想先安静休息一下。"; if("PLAY".equals(action)&&("TIRED".equals(need)||sleeping))return "我现在有点累，改天再一起玩吧。"; if("FEED".equals(action)&&!"HUNGRY".equals(need))return "我现在不饿，会自己照顾好这一餐。"; if(action.startsWith("TOUCH_")&&sleeping)return "我快睡着了，轻轻陪着我就好。"; if(action.startsWith("TOUCH_")&&affinity<55)return "我收到你的心意了，想先安静待一会儿。"; if("FAMILIAR".equals(stage))return "我知道你在陪我，心里慢慢安定下来。"; return text(action); }
  private String text(String a){return switch(a){case "FEED"->"吃完后，我满足地舔了舔嘴角。";case "PLAY"->"和你玩了一会儿，我又精神起来了。";case "KEEP_COMPANY"->"你坐在旁边后，我慢慢放松下来了。";case "TOUCH_HEAD"->"我轻轻靠近你的手，感觉很安心。";default->"你的轻轻触碰让我安心下来。";};}
}

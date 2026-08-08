package com.virtualaipet.diary;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.virtualaipet.ai.AiModels.GenerationResult;
import com.virtualaipet.ai.PetContentService;
import com.virtualaipet.api.ApiException;
import com.virtualaipet.api.UiFactText;
import com.virtualaipet.time.AppClock;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Builds daily diaries from persisted facts; AI can only rephrase an immutable snapshot. */
@Service
public class DailyDiaryService {
    private static final int MAX_DIARY_LENGTH = 220;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final PetContentService content;
    private final AppClock clock;
    private final TransactionTemplate transactions;
    private final int cutoffHour;
    private final int maxBackfillDays;
    private final long pendingTimeoutSeconds;

    public DailyDiaryService(JdbcTemplate jdbc, ObjectMapper json, PetContentService content, AppClock clock,
                             PlatformTransactionManager transactionManager,
                             @Value("${virtual-pet.diary.cutoff-hour:21}") int cutoffHour,
                             @Value("${virtual-pet.diary.max-backfill-days:3}") int maxBackfillDays,
                             @Value("${virtual-pet.diary.pending-timeout-seconds:60}") long pendingTimeoutSeconds) {
        this.jdbc = jdbc;
        this.json = json;
        this.content = content;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.cutoffHour = Math.max(0, Math.min(23, cutoffHour));
        this.maxBackfillDays = Math.max(1, Math.min(3, maxBackfillDays));
        this.pendingTimeoutSeconds = Math.max(1, pendingTimeoutSeconds);
    }

    public DiaryDetail ensureDiary(String petNo, LocalDate diaryDate) {
        return ensureDiary(petNo, diaryDate, false);
    }

    public DiaryDetail forceGenerate(String petNo, LocalDate diaryDate) {
        return ensureDiary(petNo, diaryDate, true);
    }

    /** Idempotently materializes the adoption-day memory for onboarding. */
    public DiaryDetail forceFirstMemory(String petNo) {
        Pet value = pet(petNo);
        return ensureDiary(petNo, clock.now(value.zoneId()).toLocalDate(), true);
    }

    public List<DiarySummary> listDiaries(String petNo, int requestedLimit, LocalDate beforeDate) {
        return listDiaries(petNo, requestedLimit, null, beforeDate);
    }

    public List<DiarySummary> listDiaries(String petNo, int requestedLimit, Long beforeDiaryId, LocalDate beforeDate) {
        Pet pet = pet(petNo);
        int limit = Math.max(1, Math.min(50, requestedLimit));
        DiaryCursor cursor = beforeDiaryId == null ? null : cursor(pet.id(), beforeDiaryId);
        if (beforeDiaryId != null && cursor == null) return List.of();
        String select = "SELECT d.id,d.biz_date,d.title,d.content,d.emotion,d.generation_status,CAST(d.related_event_ids AS CHAR) metadata,d.created_at,d.is_read,d.read_at,EXISTS(SELECT 1 FROM pet_diary_favorite f WHERE f.pet_id=d.pet_id AND f.diary_id=d.id) favorite FROM pet_diary d WHERE d.pet_id=?";
        String sql;
        Object[] args;
        if (cursor != null) {
            sql = select + " AND (d.created_at<? OR (d.created_at=? AND d.id<?)) ORDER BY d.created_at DESC,d.id DESC LIMIT ?";
            args = new Object[] {pet.id(), cursor.createdAt(), cursor.createdAt(), cursor.id(), limit};
        } else if (beforeDate != null) {
            sql = select + " AND d.biz_date<? ORDER BY d.created_at DESC,d.id DESC LIMIT ?";
            args = new Object[] {pet.id(), beforeDate, limit};
        } else {
            sql = select + " ORDER BY d.created_at DESC,d.id DESC LIMIT ?";
            args = new Object[] {pet.id(), limit};
        }
        return jdbc.query(sql, this::mapSummary, args);
    }

    public List<DiarySummary> listFavoriteDiaries(String petNo, int requestedLimit, LocalDate beforeDate) {
        return listFavoriteDiaries(petNo, requestedLimit, null, beforeDate);
    }

    public List<DiarySummary> listFavoriteDiaries(String petNo, int requestedLimit, Long beforeDiaryId, LocalDate beforeDate) {
        Pet pet = pet(petNo);
        int limit = Math.max(1, Math.min(50, requestedLimit));
        DiaryCursor cursor = beforeDiaryId == null ? null : cursor(pet.id(), beforeDiaryId);
        if (beforeDiaryId != null && cursor == null) return List.of();
        String select = "SELECT d.id,d.biz_date,d.title,d.content,d.emotion,d.generation_status,CAST(d.related_event_ids AS CHAR) metadata,d.created_at,d.is_read,d.read_at,TRUE favorite FROM pet_diary d JOIN pet_diary_favorite f ON f.pet_id=d.pet_id AND f.diary_id=d.id WHERE d.pet_id=?";
        String sql;
        Object[] args;
        if (cursor != null) {
            sql = select + " AND (d.created_at<? OR (d.created_at=? AND d.id<?)) ORDER BY d.created_at DESC,d.id DESC LIMIT ?";
            args = new Object[] {pet.id(), cursor.createdAt(), cursor.createdAt(), cursor.id(), limit};
        } else if (beforeDate != null) {
            sql = select + " AND d.biz_date<? ORDER BY d.created_at DESC,d.id DESC LIMIT ?";
            args = new Object[] {pet.id(), beforeDate, limit};
        } else {
            sql = select + " ORDER BY d.created_at DESC,d.id DESC LIMIT ?";
            args = new Object[] {pet.id(), limit};
        }
        return jdbc.query(sql, this::mapSummary, args);
    }

    public DiaryDetail getDiary(String petNo, LocalDate diaryDate) {
        Pet pet = pet(petNo);
        DiaryRow row = row(pet.id(), diaryDate, false);
        if (row == null) throw new ApiException(HttpStatus.NOT_FOUND, "这一天还没有共同回忆");
        jdbc.update("UPDATE pet_diary SET is_read=1,read_at=COALESCE(read_at,NOW(3)) WHERE id=? AND is_read=0", row.id());
        return detail(rowById(row.id(), false));
    }

    public DiarySummary latestEligibleDiary(String petNo) {
        // A read must never manufacture a low-value daily entry. New product
        // memories are created only by a deterministic business reason.
        return listDiaries(petNo, 1, null, null).stream().findFirst().orElse(null);
    }

    private DiaryDetail ensureDiary(String petNo, LocalDate diaryDate, boolean forced) {
        Pet pet = pet(petNo);
        if (!eligible(pet, diaryDate, forced)) throw new ApiException(HttpStatus.CONFLICT, "当前时间还不能生成这一天的日记");
        Reservation reservation = transactions.execute(status -> reserve(pet, diaryDate));
        if (!reservation.owner()) {
            // A concurrent INSERT IGNORE can observe the winner only after its transaction commits.
            DiaryRow existing = reservation.row() == null ? row(pet.id(), diaryDate, false) : reservation.row();
            if (existing == null) return ensureDiary(petNo, diaryDate, forced);
            return detail(existing);
        }

        GenerationResult generated = content.diary(content.diaryContext(pet.name(), pet.species(), diaryDate.toString(),
            reservation.snapshotJson(), reservation.snapshot().factCodes(), reservation.snapshot().userEventTypes(),
            MAX_DIARY_LENGTH, reservation.template().title(), reservation.template().content(), reservation.template().emotion()));
        boolean accepted = "SUCCESS".equals(generated.status()) && validAiDiary(generated, reservation.snapshot());
        return transactions.execute(status -> finalizeDiary(reservation, generated, accepted));
    }

    private Reservation reserve(Pet pet, LocalDate date) {
        // Avoid a next-key gap lock here: concurrent callers race only on the existing unique key.
        DiaryRow existing = row(pet.id(), date, false);
        LocalDateTime now = clock.now(pet.zoneId());
        if (existing != null) {
            if (!"PENDING".equals(existing.generationStatus())) return new Reservation(false, existing, null, null, null);
            if (Duration.between(existing.createdAt(), now).getSeconds() > pendingTimeoutSeconds) {
                jdbc.update("UPDATE pet_diary SET generation_status='FALLBACK', content_source='TEMPLATE', updated_at=? WHERE id=? AND generation_status='PENDING'",
                    now, existing.id());
                return new Reservation(false, row(pet.id(), date, false), null, null, null);
            }
            return new Reservation(false, existing, null, null, null);
        }

        FactSnapshot snapshot = aggregate(pet, date);
        DiaryTemplate template = template(snapshot);
        String snapshotJson = snapshotJson(snapshot, "PENDING", "TEMPLATE", null, 0, 0);
        int inserted = jdbc.update("""
            INSERT IGNORE INTO pet_diary
                (pet_id,biz_date,related_event_ids,title,content,emotion,content_source,generation_status,created_at,updated_at)
            VALUES (?,?,CAST(? AS JSON),?,?,?,'TEMPLATE','PENDING',?,?)
            """, pet.id(), date, snapshotJson, template.title(), template.content(), template.emotion(), now, now);
        if (inserted == 1) return new Reservation(true, row(pet.id(), date, true), snapshot, template, snapshotJson);
        return new Reservation(false, row(pet.id(), date, true), null, null, null);
    }

    private DiaryDetail finalizeDiary(Reservation reservation, GenerationResult generated, boolean accepted) {
        DiaryRow locked = rowById(reservation.row().id(), true);
        if (!"PENDING".equals(locked.generationStatus())) return detail(locked);
        boolean adoptionDay = reservation.snapshot().userEvents().stream()
            .anyMatch(event -> "ADOPTION".equals(event.subject()));
        boolean success = accepted && !adoptionDay;
        String title = success ? generated.content().summary().trim() : reservation.template().title();
        String body = success ? generated.content().diaryDraft().trim() : reservation.template().content();
        String emotion = success ? generated.content().emotion() : reservation.template().emotion();
        String status = success ? "SUCCESS" : "FALLBACK";
        String source = success ? "AI" : "TEMPLATE";
        long input = success ? generated.usage().inputTokens() : 0;
        long output = success ? generated.usage().outputTokens() : 0;
        String metadata = snapshotJson(reservation.snapshot(), status, source, success ? generated.model() : null, input, output);
        jdbc.update("""
            UPDATE pet_diary
            SET title=?,content=?,emotion=?,content_source=?,generation_status=?,related_event_ids=CAST(? AS JSON),updated_at=?
            WHERE id=? AND generation_status='PENDING'
            """, title, body, emotion, source, status, metadata, clock.now(reservation.snapshot().zoneId()), locked.id());
        recordUsage(reservation.snapshot(), generated, success, status);
        return detail(rowById(locked.id(), false));
    }

    private void recordUsage(FactSnapshot snapshot, GenerationResult generated, boolean success, String status) {
        long input = success ? generated.usage().inputTokens() : 0;
        long output = success ? generated.usage().outputTokens() : 0;
        long cost = success ? generated.usage().estimatedCostMicros() : 0;
        jdbc.update("""
            INSERT INTO ai_usage_daily (user_id,pet_id,biz_date,diary_generation_count,input_tokens,output_tokens,estimated_cost_micros)
            VALUES (?,?,?,?,?,?,?)
            ON DUPLICATE KEY UPDATE diary_generation_count=diary_generation_count+VALUES(diary_generation_count),
                input_tokens=input_tokens+VALUES(input_tokens), output_tokens=output_tokens+VALUES(output_tokens),
                estimated_cost_micros=estimated_cost_micros+VALUES(estimated_cost_micros), updated_at=NOW(3)
            """, snapshot.userId(), snapshot.petId(), snapshot.diaryDate(), success ? 1 : 0, input, output, cost);
    }

    private FactSnapshot aggregate(Pet pet, LocalDate date) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();
        List<PetEvent> events = jdbc.query("""
            SELECT r.id,r.pet_id,r.event_id,r.user_choice,r.pet_decision,
                   CAST(r.structured_result_json AS CHAR) result_json,
                   CAST(d.definition_json AS CHAR) definition_json
            FROM pet_event_record r
            LEFT JOIN event_definition d ON d.id=r.event_definition_id
            WHERE r.pet_id=? AND r.status='COMPLETED' AND r.completed_at>=? AND r.completed_at<?
            ORDER BY r.completed_at,r.id
            """, this::mapEvent, pet.id(), start, end);
        List<UserEvent> users = jdbc.query("""
            SELECT id,memory_type,subject,CAST(structured_content AS CHAR) content
            FROM pet_memory WHERE pet_id=? AND memory_status='ACTIVE'
              AND memory_type IN ('SHARED_IMPORTANT_EVENT','USER_CURRENT_STATE','USER_FACT')
              AND ((created_at>=? AND created_at<?) OR (valid_from>=? AND valid_from<?))
            ORDER BY COALESCE(valid_from, created_at),id
            """, this::mapUserEvent, pet.id(), start, end, start, end);
        List<String> moments = jdbc.query("""
            SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.sourceText'))
            FROM pet_memory WHERE pet_id=? AND memory_type='PET_ADVICE' AND created_at>=? AND created_at<?
              AND JSON_UNQUOTE(JSON_EXTRACT(structured_content,'$.sourceText')) IS NOT NULL ORDER BY created_at LIMIT 3
            """, (rs, rowNum) -> truncate(rs.getString(1), 48), pet.id(), start, end);
        List<Long> chatIds = jdbc.query("""
            SELECT id FROM pet_chat_message WHERE pet_id=? AND message_type='PROACTIVE' AND created_at>=? AND created_at<?
            ORDER BY id LIMIT 3
            """, (rs, rowNum) -> rs.getLong(1), pet.id(), start, end);
        return new FactSnapshot(pet.id(), pet.userId(), date, pet.zoneId(), pet.name(), pet.species(), events, users,
            moments, chatIds);
    }

    private DiaryTemplate template(FactSnapshot snapshot) {
        List<String> paragraphs = new ArrayList<>();
        String title = "一起生活的一天";
        String emotion = "WARM";
        for (UserEvent event : snapshot.userEvents()) {
            if (!"ADOPTION".equals(event.subject())) continue;
            paragraphs.add("今天是我们认识的第一天。你为我取了名字，从这一刻开始，我们有了一段可以继续写下去的共同生活。");
            title = "我们认识的第一天";
            emotion = "WARM";
        }
        for (UserEvent event : snapshot.userEvents()) {
            if (!"JOB_INTERVIEW".equals(event.subject())) continue;
            String outcome = event.content().path("outcome").asText("");
            if ("SUCCEEDED".equals(outcome) && event.content().path("confirmedSuccess").asBoolean(false)) {
                paragraphs.add("今天你告诉我，那场面试有了明确的好消息，你拿到了 offer。那些认真准备的时间，终于有了回应。");
                title = "我们都收到了回应";
                emotion = "HAPPY";
            } else if ("COMPLETED_POSITIVE".equals(outcome)) {
                paragraphs.add("今天你完成了那场一直让你紧张的面试。你说过程感觉还不错，不过结果还要再等等。");
                title = "我们都往前走了一点";
                emotion = "HOPEFUL";
            } else if ("PENDING_RESULT".equals(outcome)) {
                paragraphs.add("今天你完成了面试，结果还要再等等。我们先不替它下结论，把这份等待放得轻一点。");
            } else if ("FAILED".equals(outcome)) {
                paragraphs.add("今天你告诉我，面试没有得到想要的结果。这件事一定不轻松，我陪你把今天安静地放过去。");
                emotion = "THOUGHTFUL";
            } else if ("CANCELLED".equals(outcome)) {
                paragraphs.add("今天你告诉我，那场面试后来取消了。原本准备好的心情忽然空下来，我们先不用急着把它解释成别的事。");
            }
        }
        for (PetEvent event : snapshot.petEvents()) {
            if (!"D01_FOREST_BLUE_LIGHT".equals(event.eventId())) continue;
            if ("CAREFUL_OBSERVE".equals(event.decision())) {
                paragraphs.add("我也去了薄雾树林边缘。因为你提醒我别走太远，我只在那里看了看：地上有小脚印，还有一道淡淡的蓝光。后来我平安回到了湖边小屋。");
            } else if ("DEEP_EXPLORE".equals(event.decision()) && event.factCodes().contains("FOUND_BLUE_FEATHER")) {
                paragraphs.add("我沿着树林内侧的小路走了一段，发现了一根蓝色羽毛，还听见远处像翅膀掠过的声音。走得有点累，不过我平安回来了。");
                title = "雾林里的一根羽毛";
                emotion = "THOUGHTFUL";
            }
        }
        for (PetEvent event : snapshot.petEvents()) {
            if (!"D02_INJURED_XIAOLING".equals(event.eventId())) continue;
            if ("RESCUE_HOME".equals(event.decision())) {
                paragraphs.add("今天我们遇见了一只叫小翎的小鸟。它的一边翅膀看起来受伤了。后来我把它带回湖边小屋，现在它正在安静休息。我们还不知道它之后会恢复得怎么样。");
                title = "小翎在小屋休息";
                emotion = "CARING";
            } else if ("HELP_AT_FOREST".equals(event.decision())) {
                paragraphs.add("今天我们给小翎留了食物和水。我在树林边缘守了一会儿，它还留在那里，不过似乎没有刚开始那么害怕了。");
                title = "在树林边上的小翎";
                emotion = "CARING";
            } else if ("OBSERVE_FROM_DISTANCE".equals(event.decision())) {
                paragraphs.add("今天我们决定暂时不靠近小翎。我只在远一点的地方看着，它仍然留在树林边缘，之后会怎么样还没有答案。");
                title = "先把距离留给小翎";
                emotion = "THOUGHTFUL";
            }
        }
        for (PetEvent event : snapshot.petEvents()) {
            if (!"D03_XIAOLING_DEPARTURE".equals(event.eventId())) continue;
            if ("STAY_NEAR_LAKE_HOUSE".equals(event.decision())) {
                paragraphs.add("小翎最近总望向树林。我们没有替它决定去留，最后它选择留在湖边小屋附近，而不是住进屋里。树林边缘还发现了一段来源未知的淡蓝色细线。");
            } else if ("RETURN_TO_FOREST".equals(event.decision())) {
                paragraphs.add("小翎最近总望向树林。我陪它走到树林边缘，尊重它回到熟悉地方的选择。我们还注意到一段来源未知的淡蓝色细线。以后会怎样，现在还没有答案。");
            } else {
                paragraphs.add("小翎最近总望向树林。我们决定再给它一些恢复的时间，没有催促它做选择。它仍在按自己的节奏慢慢稳定下来。");
            }
            title = "小翎的选择";
            emotion = "CARING";
        }
        for (PetEvent event : snapshot.petEvents()) {
            if (!"D04_BLUE_THREAD_INVESTIGATION".equals(event.eventId())) continue;
            if ("FOLLOW_TRACE_CAREFULLY".equals(event.decision())) {
                paragraphs.add("今天我沿着林边的淡蓝细线走到低矮树枝附近，看见了更多类似细纤维和一些像旧筑巢材料的东西。它们会在特定角度反射淡蓝色，但来源仍然未知。");
            } else if ("DOCUMENT_WITHOUT_TOUCHING".equals(event.decision())) {
                paragraphs.add("今天我们没有触碰林边的淡蓝细线，只记录了位置和反光现象。线索延伸到哪里仍然未知，保持现场也是一次认真调查。");
            } else {
                paragraphs.add("今天我们选择不打扰林边的淡蓝线索，只记住当时的位置和光线。没有获得更多证据，但好奇和克制都被认真放在了心里。");
            }
            title = "林边的淡蓝线索";
            emotion = "THOUGHTFUL";
        }
        if (paragraphs.isEmpty()) {
            paragraphs.add("今天没有发生特别大的事情。我们说了几句话，我大部分时间都待在湖边小屋，听着窗外的风慢慢过去。");
            paragraphs.add("这样安安静静的一天，也算是一起生活的一部分。我把它收在这里，明天再继续陪你往前走。");
            title = "安静的一天";
            emotion = "CALM";
        }
        paragraphs.add(templateClosing(snapshot));
        String body = String.join("\n\n", paragraphs);
        if (body.length() > MAX_DIARY_LENGTH) body = body.substring(0, MAX_DIARY_LENGTH - 1) + "。";
        return new DiaryTemplate(title, body, emotion);
    }

    private boolean validAiDiary(GenerationResult generated, FactSnapshot snapshot) {
        if (generated.content() == null || blank(generated.content().summary()) || blank(generated.content().diaryDraft())
            || generated.content().summary().length() > 128 || generated.content().diaryDraft().length() < 80
            || generated.content().diaryDraft().length() > MAX_DIARY_LENGTH) return false;
        String text = generated.content().summary() + generated.content().diaryDraft();
        List<String> alwaysForbidden = List.of("狐狸", "神秘老人", "只有我懂你", "你不能离开我", "不用找医生", "我能治疗", "付费");
        if (alwaysForbidden.stream().anyMatch(text::contains)) return false;
        Set<String> facts = new LinkedHashSet<>(snapshot.factCodes());
        if (!facts.contains("FOUND_BLUE_FEATHER") && text.contains("蓝色羽毛")) return false;
        if (!facts.contains("HEARD_WING_SOUND") && (text.contains("翅膀") || text.contains("翼"))) return false;
        if (!facts.contains("VISITED_FOREST_INNER_PATH") && (text.contains("树林深处") || text.contains("树林里面"))) return false;
        boolean xiaoling = snapshot.petEvents().stream().anyMatch(event -> "D02_INJURED_XIAOLING".equals(event.eventId()));
        if (!xiaoling && text.contains("小翎")) return false;
        if (xiaoling && (text.contains("骨折") || text.contains("治愈") || text.contains("完全康复") || text.contains("魔法"))) return false;
        boolean confirmed = snapshot.userEvents().stream().anyMatch(event -> event.content().path("confirmedSuccess").asBoolean(false));
        if (!confirmed && (text.contains("通过") || text.contains("录用") || text.toLowerCase().contains("offer"))) return false;
        return true;
    }

    /**
     * Fallback diaries remain grounded in the saved snapshot.  Vary only this
     * non-factual closing so consecutive real diary entries do not read like
     * copies of one another.
     */
    private String templateClosing(FactSnapshot snapshot) {
        return switch (Math.floorMod(snapshot.diaryDate().getDayOfYear(), 3)) {
            case 0 -> "我把今天确实发生的事收在这里，等以后再和你一起回看。";
            case 1 -> "今天就先记到这里，我们明天再继续把日子慢慢过下去。";
            default -> "这些小小的经历被留在了今天，也留在了我们共同的日常里。";
        };
    }

    private void backfill(Pet pet, boolean includeCurrentEligible) {
        LocalDate latest = latestEligibleDate(pet);
        if (latest == null) return;
        for (int index = 0; index < maxBackfillDays; index++) {
            LocalDate date = latest.minusDays(index);
            if (date.isBefore(pet.birthDate())) break;
            if (!includeCurrentEligible && index == 0) continue;
            if (row(pet.id(), date, false) == null) ensureDiary(pet.petNo(), date, false);
        }
    }

    private LocalDate latestEligibleDate(Pet pet) {
        LocalDateTime now = clock.now(pet.zoneId());
        LocalDate candidate = now.getHour() >= cutoffHour ? now.toLocalDate() : now.toLocalDate().minusDays(1);
        return candidate.isBefore(pet.birthDate()) ? null : candidate;
    }

    private boolean eligible(Pet pet, LocalDate date, boolean forced) {
        LocalDateTime now = clock.now(pet.zoneId());
        if (date.isAfter(now.toLocalDate()) || date.isBefore(pet.birthDate())) return false;
        return forced || !date.equals(now.toLocalDate()) || now.getHour() >= cutoffHour;
    }

    private DiaryRow row(long petId, LocalDate date, boolean lock) {
        String sql = "SELECT id,biz_date,title,content,emotion,generation_status,CAST(related_event_ids AS CHAR) metadata,created_at,is_read,read_at FROM pet_diary WHERE pet_id=? AND biz_date=?" + (lock ? " FOR UPDATE" : "");
        return jdbc.query(sql, this::mapRow, petId, date).stream().findFirst().orElse(null);
    }

    private DiaryRow rowById(long id, boolean lock) {
        String sql = "SELECT id,biz_date,title,content,emotion,generation_status,CAST(related_event_ids AS CHAR) metadata,created_at,is_read,read_at FROM pet_diary WHERE id=?" + (lock ? " FOR UPDATE" : "");
        return jdbc.query(sql, this::mapRow, id).stream().findFirst().orElseThrow();
    }

    private DiaryCursor cursor(long petId, long diaryId) {
        return jdbc.query("SELECT id,created_at FROM pet_diary WHERE pet_id=? AND id=?", (rs, rowNum) -> {
            Timestamp createdAt = rs.getTimestamp("created_at");
            return new DiaryCursor(rs.getLong("id"), createdAt == null ? LocalDateTime.MIN : createdAt.toLocalDateTime());
        }, petId, diaryId).stream().findFirst().orElse(null);
    }

    private Pet pet(String petNo) {
        return jdbc.query("""
            SELECT p.id,p.user_id,p.pet_no,p.name,p.species,p.birth_time,u.timezone FROM pet p JOIN `user` u ON u.id=p.user_id
            WHERE p.pet_no=? AND p.status=1
            """, (rs, rowNum) -> new Pet(rs.getLong("id"), rs.getLong("user_id"), rs.getString("pet_no"),
            rs.getString("name"), rs.getString("species"), rs.getTimestamp("birth_time").toLocalDateTime().toLocalDate(),
            zone(rs.getString("timezone"))), petNo).stream().findFirst()
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "宠物不存在"));
    }

    private PetEvent mapEvent(ResultSet rs, int rowNum) throws SQLException {
        JsonNode result = read(rs.getString("result_json"));
        List<String> facts = new ArrayList<>();
        for (JsonNode node : result.path("facts")) {
            String code = node.isTextual() ? node.asText() : node.path("factCode").asText();
            if (!code.isBlank()) facts.add(code);
        }
        List<String> items = new ArrayList<>();
        for (JsonNode node : result.path("itemsGranted")) {
            String item = node.isTextual() ? node.asText() : node.path("itemId").asText();
            if (!item.isBlank()) items.add(item);
        }
        if (items.contains("BLUE_FEATHER") && !hasInventory(rs.getLong("id"), "BLUE_FEATHER")) {
            facts.remove("FOUND_BLUE_FEATHER");
            items.remove("BLUE_FEATHER");
        }
        JsonNode definition = read(rs.getString("definition_json"));
        String eventId = rs.getString("event_id");
        String rawDecision = rs.getString("pet_decision");
        String locationCode = firstText(result, "location", "clueLocation");
        String npcStatusCode = firstText(result, "npcStatus", "xiaolingStatus");
        String npcLocationCode = firstText(result, "npcLocation", "xiaolingLocation");
        Integer relationshipDelta = result.has("relationshipDelta") && result.path("relationshipDelta").canConvertToInt()
            ? result.path("relationshipDelta").asInt() : null;
        String resultText = UiFactText.resultText(eventId, rawDecision, result);
        if ("D01_FOREST_BLUE_LIGHT".equals(eventId) && "DEEP_EXPLORE".equals(rawDecision)
            && !facts.contains("FOUND_BLUE_FEATHER")) {
            resultText = "它从树林深处平安回来，并记下了听见的声音。";
        }
        return new PetEvent(rs.getLong("id"), rs.getLong("pet_id"), eventId,
            textOr(definition.path("title").asText(null), UiFactText.eventTitle(eventId)), rawDecision,
            optionText(definition, rs.getString("user_choice")), UiFactText.decision(rawDecision),
            resultText, locationCode,
            npcStatusCode == null && npcLocationCode == null ? null : "小翎",
            UiFactText.npcStatus(npcStatusCode), UiFactText.location(npcLocationCode), relationshipDelta,
            facts, UiFactText.confirmedFacts(result), items);
    }

    private boolean hasInventory(long eventRecordId, String itemId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM pet_inventory WHERE source_event_record_id=? AND item_id=? AND quantity>=1", Integer.class, eventRecordId, itemId);
        return count != null && count > 0;
    }

    private UserEvent mapUserEvent(ResultSet rs, int rowNum) throws SQLException {
        return new UserEvent(rs.getLong("id"), rs.getString("memory_type"), rs.getString("subject"), read(rs.getString("content")));
    }

    private DiaryRow mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp time = rs.getTimestamp("created_at");
        Timestamp readAt = rs.getTimestamp("read_at");
        return new DiaryRow(rs.getLong("id"), rs.getObject("biz_date", LocalDate.class), rs.getString("title"), rs.getString("content"),
            rs.getString("emotion"), rs.getString("generation_status"), rs.getString("metadata"), time == null ? null : time.toLocalDateTime(),
            rs.getBoolean("is_read"), readAt == null ? null : readAt.toLocalDateTime());
    }

    private DiarySummary mapSummary(ResultSet rs, int rowNum) throws SQLException {
        JsonNode metadata = read(rs.getString("metadata"));
        JsonNode snapshot = metadata.path("factSnapshot");
        Timestamp createdAt = rs.getTimestamp("created_at");
        Timestamp readAt = rs.getTimestamp("read_at");
        return new DiarySummary(rs.getLong("id"), rs.getObject("biz_date", LocalDate.class), rs.getString("title"), preview(rs.getString("content")),
            rs.getString("generation_status"), snapshot.path("petEventCodes").size() > 0, snapshot.path("userEventTypes").size() > 0,
            createdAt == null ? null : createdAt.toLocalDateTime(), readAt == null ? null : readAt.toLocalDateTime(),
            rs.getBoolean("is_read"), rs.getBoolean("favorite"));
    }

    private DiaryDetail detail(DiaryRow row) {
        JsonNode snapshot = read(row.metadata());
        JsonNode facts = snapshot.path("factSnapshot");
        List<DiaryEventDetail> eventDetails = new ArrayList<>();
        for (JsonNode event : facts.path("petEvents")) {
            List<String> newFacts = textList(event.path("newFacts"));
            if (newFacts.isEmpty()) {
                for (JsonNode code : event.path("factCodes")) {
                    String value = UiFactText.fact(code.asText());
                    if (value != null && !newFacts.contains(value)) newFacts.add(value);
                }
            }
            String rawDecision = event.path("decision").asText(null);
            Integer relationshipDelta = event.has("relationshipDelta") && event.path("relationshipDelta").canConvertToInt()
                ? event.path("relationshipDelta").asInt() : null;
            String locationCode = blankToNull(event.path("locationCode").asText(null));
            String rawLocation = blankToNull(event.path("location").asText(null));
            String locationDisplayName = UiFactText.location(locationCode == null ? rawLocation : locationCode);
            if (locationDisplayName == null && rawLocation != null && !looksInternalCode(rawLocation)) {
                locationDisplayName = rawLocation;
            }
            eventDetails.add(new DiaryEventDetail(
                textOr(event.path("title").asText(null), UiFactText.eventTitle(event.path("eventId").asText())),
                blankToNull(event.path("userAdvice").asText(null)),
                textOr(event.path("petDecision").asText(null), UiFactText.decision(rawDecision)),
                blankToNull(event.path("resultText").asText(null)),
                locationCode, locationDisplayName,
                blankToNull(event.path("npcName").asText(null)),
                blankToNull(event.path("npcStatus").asText(null)),
                blankToNull(event.path("npcLocation").asText(null)), relationshipDelta, newFacts));
        }
        List<DiaryUserMoment> userMoments = new ArrayList<>();
        for (JsonNode event : facts.path("userEvents")) {
            String summary = blankToNull(event.path("summary").asText(null));
            String outcome = UiFactText.outcome(event.path("outcome").asText(null));
            String emotion = blankToNull(event.path("emotion").asText(null));
            if (summary != null || outcome != null || emotion != null) {
                userMoments.add(new DiaryUserMoment(summary, outcome, emotion));
            }
        }
        return new DiaryDetail(row.id(), row.date(), row.title(), row.content(), row.emotion(), row.generationStatus(),
            facts.path("petEventCodes").size() > 0, facts.path("userEventTypes").size() > 0, row.createdAt(), row.readAt(),
            eventDetails, userMoments, textList(facts.path("sharedMoments")));
    }

    private String snapshotJson(FactSnapshot snapshot, String status, String mode, String model, long input, long output) {
        Map<String, Object> fact = new LinkedHashMap<>();
        fact.put("pet", Map.of("name", snapshot.petName(), "species", snapshot.species()));
        fact.put("petEvents", snapshot.petEvents().stream().map(event -> {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("eventId", event.eventId());
            value.put("title", event.title());
            value.put("decision", event.decision());
            putIfPresent(value, "userAdvice", event.userAdvice());
            putIfPresent(value, "petDecision", event.petDecision());
            putIfPresent(value, "resultText", event.resultText());
            putIfPresent(value, "locationCode", event.locationCode());
            putIfPresent(value, "location", UiFactText.location(event.locationCode()));
            putIfPresent(value, "npcName", event.npcName());
            putIfPresent(value, "npcStatus", event.npcStatus());
            putIfPresent(value, "npcLocation", event.npcLocation());
            if (event.relationshipDelta() != null) value.put("relationshipDelta", event.relationshipDelta());
            value.put("factCodes", event.factCodes());
            value.put("newFacts", event.factDescriptions());
            value.put("itemsGranted", event.items());
            return value;
        }).toList());
        fact.put("userEvents", snapshot.userEvents().stream().map(event -> Map.of(
            "eventType", event.subject(), "outcome", event.content().path("outcome").asText(""),
            "confirmedSuccess", event.content().path("confirmedSuccess").asBoolean(false),
            "summary", event.content().path("summary").asText(""), "emotion", event.content().path("emotion").asText(""))).toList());
        fact.put("sharedMoments", snapshot.sharedMoments());
        fact.put("petEventCodes", snapshot.petEvents().stream().map(PetEvent::eventId).toList());
        fact.put("factCodes", snapshot.factCodes());
        fact.put("userEventTypes", snapshot.userEventTypes());
        fact.put("userEventOutcomes", snapshot.userEvents().stream().map(event -> event.content().path("outcome").asText()).filter(value -> !value.isBlank()).toList());
        fact.put("confirmedUserSuccesses", snapshot.userEvents().stream().filter(event -> event.content().path("confirmedSuccess").asBoolean(false)).map(UserEvent::subject).toList());
        fact.put("itemsGranted", snapshot.petEvents().stream().flatMap(event -> event.items().stream()).toList());
        fact.put("unresolvedClues", snapshot.petEvents().stream().flatMap(event -> event.factCodes().stream()).filter(code -> code.startsWith("SAW_") || code.startsWith("FOUND_SMALL") || code.startsWith("HEARD_")).toList());
        List<String> negatives = new ArrayList<>(List.of("NO_FOX", "NO_INJURY", "NO_UNKNOWN_NPC"));
        if (!snapshot.factCodes().contains("FOUND_BLUE_FEATHER")) negatives.add("NO_BLUE_FEATHER");
        fact.put("negativeFacts", negatives);
        Map<String, Object> refs = Map.of("eventRecordIds", snapshot.petEvents().stream().map(PetEvent::id).toList(),
            "memoryIds", snapshot.userEvents().stream().map(UserEvent::id).toList(), "chatMessageIds", snapshot.chatMessageIds());
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", 2);
        root.put("diaryDate", snapshot.diaryDate().toString());
        root.put("timezone", snapshot.zoneId().getId());
        root.put("factSnapshot", fact);
        root.put("sourceReferences", refs);
        root.put("generation", Map.of("mode", mode, "status", status, "model", model == null ? "" : model,
            "inputTokens", input, "outputTokens", output));
        return toJson(root);
    }

    private JsonNode read(String raw) {
        try { return raw == null || raw.isBlank() ? json.createObjectNode() : json.readTree(raw); }
        catch (Exception exception) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "日记事实快照无法解析"); }
    }

    private String toJson(Object value) {
        try { return json.writeValueAsString(value); }
        catch (JsonProcessingException exception) { throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "日记事实快照无法保存"); }
    }

    private ZoneId zone(String value) {
        try { return ZoneId.of(value == null || value.isBlank() ? "Asia/Shanghai" : value); }
        catch (Exception ignored) { return ZoneId.of("Asia/Shanghai"); }
    }

    private String preview(String text) { return truncate(text == null ? "" : text.replace('\n', ' '), 52); }
    private String truncate(String value, int max) { return value == null ? "" : value.length() <= max ? value : value.substring(0, max) + "…"; }
    private boolean blank(String value) { return value == null || value.isBlank(); }

    private String blankToNull(String value) { return blank(value) ? null : value.trim(); }

    private boolean looksInternalCode(String value) { return value != null && value.matches("^[A-Z][A-Z0-9_]*$"); }

    private String textOr(String value, String fallback) {
        String primary = blankToNull(value);
        return primary == null ? fallback : primary;
    }

    private String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            String value = blankToNull(node.path(field).asText(null));
            if (value != null && !"UNKNOWN".equals(value)) return value;
        }
        return null;
    }

    private String optionText(JsonNode definition, String optionId) {
        if (blank(optionId)) return null;
        for (JsonNode option : definition.path("options")) {
            if (optionId.equals(option.path("optionId").asText())) {
                return blankToNull(option.path("text").asText(null));
            }
        }
        return UiFactText.decision(optionId);
    }

    private List<String> textList(JsonNode values) {
        List<String> result = new ArrayList<>();
        if (!values.isArray()) return result;
        for (JsonNode value : values) {
            String text = blankToNull(value.asText(null));
            if (text != null && !result.contains(text)) result.add(text);
        }
        return result;
    }

    private void putIfPresent(Map<String, Object> target, String key, Object value) {
        if (value instanceof String text && blank(text)) return;
        if (value != null) target.put(key, value);
    }

    public record DiarySummary(long diaryId, LocalDate diaryDate, String title, String preview, String generationStatus,
                               boolean hasPetEvent, boolean hasUserEvent, LocalDateTime createdAt, LocalDateTime readAt,
                               boolean read, boolean favorite) {}
    public record DiaryDetail(long diaryId, LocalDate diaryDate, String title, String content, String emotion, String generationStatus,
                              boolean hasPetEvent, boolean hasUserEvent, LocalDateTime createdAt, LocalDateTime readAt,
                              List<DiaryEventDetail> events, List<DiaryUserMoment> userMoments,
                              List<String> sharedMoments) {}
    public record DiaryEventDetail(String title, String userAdvice, String petDecision, String resultText,
                                   String locationCode, String locationDisplayName, String npcName, String npcStatus, String npcLocation,
                                   Integer relationshipDelta, List<String> newFacts) {}
    public record DiaryUserMoment(String summary, String outcome, String emotion) {}
    private record Pet(long id, long userId, String petNo, String name, String species, LocalDate birthDate, ZoneId zoneId) {}
    private record PetEvent(long id, long petId, String eventId, String title, String decision,
                            String userAdvice, String petDecision, String resultText, String locationCode,
                            String npcName, String npcStatus, String npcLocation, Integer relationshipDelta,
                            List<String> factCodes, List<String> factDescriptions, List<String> items) {}
    private record UserEvent(long id, String memoryType, String subject, JsonNode content) {}
    private record FactSnapshot(long petId, long userId, LocalDate diaryDate, ZoneId zoneId, String petName, String species,
                                List<PetEvent> petEvents, List<UserEvent> userEvents, List<String> sharedMoments,
                                List<Long> chatMessageIds) {
        List<String> factCodes() { return petEvents.stream().flatMap(event -> event.factCodes().stream()).distinct().toList(); }
        List<String> userEventTypes() { return userEvents.stream().map(UserEvent::subject).distinct().toList(); }
    }
    private record DiaryTemplate(String title, String content, String emotion) {}
    private record DiaryRow(long id, LocalDate date, String title, String content, String emotion, String generationStatus,
                            String metadata, LocalDateTime createdAt, boolean read, LocalDateTime readAt) {}
    private record DiaryCursor(long id, LocalDateTime createdAt) {}
    private record Reservation(boolean owner, DiaryRow row, FactSnapshot snapshot, DiaryTemplate template, String snapshotJson) {}
}

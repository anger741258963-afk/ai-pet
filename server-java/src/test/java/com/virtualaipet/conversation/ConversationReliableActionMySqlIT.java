package com.virtualaipet.conversation;

import static com.virtualaipet.conversation.ConversationModels.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.virtualaipet.chat.ChatIntent;
import com.virtualaipet.memory.OpenTopicService;
import com.virtualaipet.memory.UserEventFollowupService;
import com.virtualaipet.api.ApiModels.PetReplyRequest;
import com.virtualaipet.service.GeneralAiReplyWorkflow;
import com.virtualaipet.service.PetService;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Real MySQL gates. The launcher always creates and drops a uniquely named database. */
@SpringBootTest(properties = {
    "virtual-pet.ai.mode=template",
    "virtual-pet.push.enabled=false",
    "virtual-pet.push.dispatcher-enabled=false",
    "virtual-pet.analytics.aggregation-enabled=false"
})
@EnabledIfSystemProperty(named = "conversation.mysql.it", matches = "true")
class ConversationReliableActionMySqlIT {
    @Autowired JdbcTemplate jdbc;
    @Autowired RelevantMemoryRetriever retriever;
    @Autowired ReliableActionService actions;
    @Autowired OpenTopicService openTopics;
    @Autowired UserEventFollowupService userEventFollowups;
    @Autowired GeneralAiReplyWorkflow generalReplies;
    @Autowired PetService petService;

    private long petId;
    private String petNo;
    private final LocalDateTime now = LocalDateTime.of(2026, 8, 4, 12, 0);

    @BeforeEach
    void seed() {
        String suffix = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO `user`(user_no,auth_type,device_id,timezone) VALUES (?,'DEVICE',?,'Asia/Shanghai')",
            "USR_CONV_" + suffix, "CONVERSATION-IT-" + suffix);
        long userId = jdbc.queryForObject("SELECT id FROM `user` WHERE device_id=?", Long.class,
            "CONVERSATION-IT-" + suffix);
        petNo = "PET_CONV_" + suffix;
        jdbc.update("INSERT INTO pet(user_id,pet_no,species,name,birth_time) VALUES (?,?,'CAT','团子',?)",
            userId, petNo, now.minusDays(2));
        petId = jdbc.queryForObject("SELECT id FROM pet WHERE pet_no=?", Long.class, petNo);
        jdbc.update("INSERT INTO pet_state(pet_id,current_status,current_location,current_action,personality_json,state_started_at,last_advance_time) VALUES (?,'HOME_IDLE','LAKE_HOUSE','IDLE',CAST('{}' AS JSON),?,?)",
            petId, now, now);
    }

    @Test
    void relevantMemoryEditAndDeleteAreImmediatelyVisible() {
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,valid_from,valid_until,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'USER_UPCOMING_EVENT','JOB_INTERVIEW',JSON_OBJECT('sourceText','我周五面试','summary','周五面试','eventDate','2026-08-07'),80,1,'ACTIVE',?,?,JSON_ARRAY('面试'),'IT:INTERVIEW',1)",
            petId, now.minusDays(1), now.plusDays(10));
        long interviewId = jdbc.queryForObject("SELECT id FROM pet_memory WHERE pet_id=? AND dedup_key='IT:INTERVIEW'", Long.class, petId);
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,recall_tags,dedup_key,is_user_confirmed,is_important) VALUES (?,'USER_PREFERENCE','HOT_COFFEE',JSON_OBJECT('sourceText','我喜欢热咖啡','summary','喜欢热咖啡'),99,1,'ACTIVE',JSON_ARRAY('咖啡'),'IT:COFFEE',1,1)", petId);

        List<RetrievedMemory> first = retriever.retrieve(petId, "我之前说面试是哪天", ChatIntent.MEMORY_COMMAND, now, 3);
        assertThat(first).extracting(RetrievedMemory::id).contains(interviewId);
        assertThat(first).extracting(RetrievedMemory::text).noneMatch(value -> value.contains("咖啡"));

        ActionResult corrected = actions.execute(reality("NONE", "HOME_IDLE"), "不是周五，是周六", 9004).orElseThrow();
        assertThat(corrected.status()).isEqualTo(ActionStatus.SUCCESS);
        List<RetrievedMemory> edited = retriever.retrieve(petId, "面试是周六吗", ChatIntent.MEMORY_COMMAND, now.plusMinutes(20), 3);
        assertThat(edited).extracting(RetrievedMemory::text).contains("周六面试").noneMatch(value -> value.contains("周五"));

        ActionResult forgotten = actions.execute(reality("NONE", "HOME_IDLE"), "忘掉面试", 9005).orElseThrow();
        assertThat(forgotten.status()).isEqualTo(ActionStatus.SUCCESS);
        List<RetrievedMemory> deleted = retriever.retrieve(petId, "我之前说面试是哪天", ChatIntent.MEMORY_COMMAND, now.plusHours(2), 3);
        assertThat(deleted).extracting(RetrievedMemory::id).doesNotContain(interviewId);
    }

    @Test
    void normalRecallExecutesBeforeClaimAndStoryRecallIsRejected() {
        jdbc.update("UPDATE pet_state SET current_status='NORMAL_OUTING',current_location='NEIGHBORHOOD',current_action='WALK',state_expected_end_at=? WHERE pet_id=?",
            now.plusSeconds(60), petId);
        ActionResult normal = actions.execute(reality("NORMAL", "NORMAL_OUTING"), "回家吧", 9001).orElseThrow();
        assertThat(normal.status()).isEqualTo(ActionStatus.SUCCESS);
        assertThat(normal.userSafeMessageHint()).contains("已经回到");
        assertThat(jdbc.queryForObject("SELECT current_status FROM pet_state WHERE pet_id=?", String.class, petId)).isEqualTo("HOME_IDLE");

        jdbc.update("UPDATE pet_state SET current_status='OUTING',current_location='MIST_FOREST',current_action='WALK',state_expected_end_at=? WHERE pet_id=?",
            now.plusMinutes(2), petId);
        ActionResult story = actions.execute(reality("STORY", "OUTING"), "回来吧", 9002).orElseThrow();
        assertThat(story.status()).isEqualTo(ActionStatus.REJECTED);
        assertThat(story.userSafeMessageHint()).doesNotContain("已经回家");
        assertThat(jdbc.queryForObject("SELECT current_status FROM pet_state WHERE pet_id=?", String.class, petId)).isEqualTo("OUTING");
    }

    @Test
    void recallQuestionCannotMutateButExplicitRequestDoes() {
        jdbc.update("UPDATE pet_state SET current_status='NORMAL_OUTING',current_location='NEIGHBORHOOD',current_action='WALK',state_expected_end_at=? WHERE pet_id=?",
            now.plusSeconds(60), petId);

        assertThat(actions.execute(reality("NORMAL", "NORMAL_OUTING"), "你回来了吗？", 9200)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT current_status FROM pet_state WHERE pet_id=?", String.class, petId))
            .isEqualTo("NORMAL_OUTING");

        assertThat(actions.execute(reality("NORMAL", "NORMAL_OUTING"), "回来吧", 9201)).isPresent();
        assertThat(jdbc.queryForObject("SELECT current_status FROM pet_state WHERE pet_id=?", String.class, petId))
            .isEqualTo("HOME_IDLE");
    }

    @Test
    void userSelfStatementCannotAdvanceStoryButPetAdviceCan() {
        long definitionId = jdbc.queryForObject(
            "SELECT id FROM event_definition WHERE event_id='D01_FOREST_BLUE_LIGHT' AND version=1",
            Long.class);
        jdbc.update("INSERT INTO pet_event_record(pet_id,event_definition_id,event_id,event_version,chapter_id,chapter_cycle,status,trigger_time,choice_deadline_at,structured_result_json,idempotency_key) VALUES (?,?,'D01_FOREST_BLUE_LIGHT',1,'CHAPTER_1',1,'WAITING_USER_CHOICE',?,?,CAST('{}' AS JSON),?)",
            petId, definitionId, now, now.plusMinutes(10), "IT:ADVICE:" + petId);
        long eventRecordId = jdbc.queryForObject(
            "SELECT id FROM pet_event_record WHERE pet_id=? AND event_id='D01_FOREST_BLUE_LIGHT'",
            Long.class, petId);

        petService.reply(petNo, new PetReplyRequest("我可以去医院", "user-plan-" + petId, "GENERAL_CHAT"));
        assertThat(jdbc.queryForObject("SELECT status FROM pet_event_record WHERE id=?", String.class, eventRecordId))
            .isEqualTo("WAITING_USER_CHOICE");
        assertThat(jdbc.queryForObject("SELECT current_status FROM pet_state WHERE pet_id=?", String.class, petId))
            .isEqualTo("HOME_IDLE");

        petService.reply(petNo, new PetReplyRequest("可以去", "pet-advice-" + petId, "GENERAL_CHAT"));
        assertThat(jdbc.queryForObject("SELECT status FROM pet_event_record WHERE id=?", String.class, eventRecordId))
            .isIn("EXECUTING", "SKIPPED");
        assertThat(jdbc.queryForObject("SELECT user_choice FROM pet_event_record WHERE id=?", String.class, eventRecordId))
            .isNotBlank();
    }

    @Test
    void waitingEventFactQuestionIsConsumedWithoutAdvancingAdvice() {
        LocalDateTime eventNow = LocalDateTime.now();
        jdbc.update("UPDATE pet_state SET current_status='RESTING',current_location='LAKE_HOUSE',current_action='IDLE',mood=50 WHERE pet_id=?",
            petId);
        long definitionId = jdbc.queryForObject(
            "SELECT id FROM event_definition WHERE event_id='D01_FOREST_BLUE_LIGHT' AND version=1",
            Long.class);
        jdbc.update("INSERT INTO pet_event_record(pet_id,event_definition_id,event_id,event_version,chapter_id,chapter_cycle,status,trigger_time,choice_deadline_at,structured_result_json,idempotency_key) VALUES (?,?,'D01_FOREST_BLUE_LIGHT',1,'CHAPTER_1',1,'WAITING_USER_CHOICE',?,?,CAST('{}' AS JSON),?)",
            petId, definitionId, eventNow, eventNow.plusMinutes(30), "IT:WAITING-FACT:" + petId);
        long eventRecordId = jdbc.queryForObject(
            "SELECT id FROM pet_event_record WHERE pet_id=? AND idempotency_key=?",
            Long.class, petId, "IT:WAITING-FACT:" + petId);

        var clicked = petService.reply(petNo, new PetReplyRequest(
            "那道蓝色微光安全吗？", "event-safety-" + petId, "EVENT_QUICK_QUESTION",
            eventRecordId, null, null, null, null));

        assertThat(clicked.reply()).contains("不能确定", "仍然未知");
        assertThat(jdbc.queryForObject("SELECT status FROM pet_event_record WHERE id=?", String.class, eventRecordId))
            .isEqualTo("WAITING_USER_CHOICE");
        assertThat(jdbc.queryForObject("SELECT user_choice FROM pet_event_record WHERE id=?", String.class, eventRecordId))
            .isNull();
        assertThat(jdbc.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.semanticKey')) FROM pet_chat_message WHERE pet_id=? AND request_id=?",
            String.class, petId, "event-safety-" + petId)).isEqualTo("EVENT_SAFETY");
        assertThat(petService.state(petNo).pendingDecision().consumedQuestionKeys())
            .contains("EVENT_SAFETY");

        var manual = petService.reply(petNo, new PetReplyRequest(
            "那边会不会危险？", "event-safety-manual-" + petId, "GENERAL_CHAT"));
        assertThat(manual.reply()).contains("不能确定", "仍然未知");
        assertThat(jdbc.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(structured_metadata_json,'$.semanticKey')) FROM pet_chat_message WHERE pet_id=? AND request_id=?",
            String.class, petId, "event-safety-manual-" + petId)).isEqualTo("EVENT_SAFETY");
        assertThat(jdbc.queryForObject("SELECT status FROM pet_event_record WHERE id=?", String.class, eventRecordId))
            .isEqualTo("WAITING_USER_CHOICE");

        petService.reply(petNo, new PetReplyRequest("别过去", "event-advice-" + petId, "GENERAL_CHAT"));
        assertThat(jdbc.queryForObject("SELECT status FROM pet_event_record WHERE id=?", String.class, eventRecordId))
            .isIn("EXECUTING", "SKIPPED");
        assertThat(jdbc.queryForObject("SELECT user_choice FROM pet_event_record WHERE id=?", String.class, eventRecordId))
            .isNotBlank();
    }

    @Test
    void multipleOpenTopicsResolveOnlyExplicitPlanAndAmbiguousReturnDoesNothing() {
        for (String subject : List.of("HOSPITAL_VISIT", "JOB_INTERVIEW", "DEFENSE")) {
            String alias = switch (subject) {
                case "HOSPITAL_VISIT" -> "医院";
                case "JOB_INTERVIEW" -> "面试";
                default -> "答辩";
            };
            jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,valid_from,valid_until,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'OPEN_TOPIC',?,JSON_OBJECT('sourceText',?,'title',?,'status','PENDING','dueAt','2026-08-04','eventDate','2026-08-04','followUpWindowEnd','2026-08-06T21:00:00'),80,1,'ACTIVE',?,?,JSON_ARRAY(?),?,1)",
                petId, subject, "今天" + alias, alias, now.minusDays(1), now.plusDays(2), alias, "IT:TOPIC:" + subject);
        }

        assertThat(openTopics.handleUserMessage(petId, 9099, "医院结束了吗？", now)).isEmpty();
        assertThat(activeTopicCount()).isEqualTo(3);
        assertThat(openTopics.handleUserMessage(petId, 9100, "我回来了", now)).isEmpty();
        assertThat(activeTopicCount()).isEqualTo(3);
        assertThat(openTopics.handleUserMessage(petId, 9101, "答辩结束了", now)).isPresent();
        assertThat(activeTopicCount()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT memory_status FROM pet_memory WHERE pet_id=? AND dedup_key='IT:TOPIC:DEFENSE'", String.class, petId))
            .isEqualTo("EXPIRED");
    }

    @Test
    void retrievalIsReadOnlyUntilMemoryWasActuallyUsed() {
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'USER_FACT','USER_WORK',JSON_OBJECT('summary','用户正在准备工作汇报'),80,1,'ACTIVE',JSON_ARRAY('工作'),'IT:USAGE',1)", petId);
        long memoryId = jdbc.queryForObject("SELECT id FROM pet_memory WHERE pet_id=? AND dedup_key='IT:USAGE'", Long.class, petId);
        List<RetrievedMemory> values = retriever.retrieve(petId, "工作汇报", ChatIntent.OPEN_COMPANION_CHAT,
            ConversationSubject.USER, now, 3);
        assertThat(values).extracting(RetrievedMemory::id).contains(memoryId);
        assertThat(jdbc.queryForObject("SELECT recall_count FROM pet_memory WHERE id=?", Integer.class, memoryId)).isZero();
        retriever.recordUsed(List.of(memoryId), now);
        assertThat(jdbc.queryForObject("SELECT recall_count FROM pet_memory WHERE id=?", Integer.class, memoryId)).isEqualTo(1);
    }

    @Test
    void userSubjectEligibilityIsAppliedBeforeCandidateLimit() {
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'USER_FACT','USER_WORK',JSON_OBJECT('summary','用户正在准备工作汇报'),10,1,'ACTIVE',JSON_ARRAY('工作'),'IT:USER:LOW',1)", petId);
        for (int index = 0; index < 50; index++) {
            jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,recall_tags,dedup_key,is_user_confirmed,is_important) VALUES (?,'PET_EXPERIENCE','FOREST',JSON_OBJECT('summary',?),100,1,'ACTIVE',JSON_ARRAY('树林'),?,1,1)",
                petId, "宠物树林经历" + index, "IT:PET:HIGH:" + index);
        }

        List<RetrievedMemory> values = retriever.retrieve(petId, "工作汇报", ChatIntent.OPEN_COMPANION_CHAT,
            ConversationSubject.USER, now, 3);
        assertThat(values).extracting(RetrievedMemory::text).contains("用户正在准备工作汇报");
        assertThat(values).extracting(RetrievedMemory::text).noneMatch(value -> value.contains("宠物树林经历"));
    }

    @Test
    void diagnosticMetadataContainsOnlyStructuredFields() {
        String first = "我明天去医院，内部隐私标记-A";
        String second = "有点紧张，内部隐私标记-B";
        generalReplies.prepare(petNo, new PetReplyRequest(first, "metadata-first-" + petId, "GENERAL_CHAT"));
        generalReplies.prepare(petNo, new PetReplyRequest(second, "metadata-second-" + petId, "GENERAL_CHAT"));
        String metadata = jdbc.queryForObject("SELECT CAST(structured_metadata_json AS CHAR) FROM pet_chat_message WHERE pet_id=? AND role='PET' AND message_type='NORMAL' ORDER BY id DESC LIMIT 1", String.class, petId);
        assertThat(metadata).doesNotContain(first, second, "内部隐私标记-A", "内部隐私标记-B");
        assertThat(metadata).contains("detectedSubject", "speechAct", "actionTarget", "topicType",
            "selectedMemoryIds", "oldConversationFocus", "newConversationFocus", "selectedRoute");
    }

    @Test
    void hospitalPlanPayoffResolvesWithoutSelectingCompletedPetEvent() {
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,valid_from,valid_until,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'USER_UPCOMING_EVENT','HOSPITAL_VISIT',JSON_OBJECT('sourceText','我明天要去医院','summary','明天去医院','eventDate',?,'eventStatus','UPCOMING'),86,1,'ACTIVE',?,?,JSON_ARRAY('医院'),'IT:HOSPITAL',1)",
            petId, now.toLocalDate().toString(), now.minusDays(1), now.plusDays(2));
        long hospitalId = jdbc.queryForObject("SELECT id FROM pet_memory WHERE pet_id=? AND dedup_key='IT:HOSPITAL'", Long.class, petId);
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,valid_from,valid_until,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'OPEN_TOPIC','HOSPITAL_VISIT',JSON_OBJECT('sourceText','我明天要去医院','title','去医院','status','PENDING','followUpWindowEnd',? ),86,1,'ACTIVE',?,?,JSON_ARRAY('医院'),'IT:HOSPITAL:TOPIC',1)",
            petId, now.plusDays(1).toString(), now.minusDays(1), now.plusDays(2));
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'PET_EXPERIENCE','D01_FOREST_BLUE_LIGHT',JSON_OBJECT('summary','薄雾树林的小脚印和淡蓝光'),99,1,'ACTIVE',JSON_ARRAY('树林','蓝光'),'IT:FOREST',1)", petId);

        var result = openTopics.handleUserMessage(petId, 9010, "我今天从医院回来了", now);
        assertThat(result).isPresent();
        List<RetrievedMemory> relevant = retriever.retrieve(petId, "我今天从医院回来了", ChatIntent.OPEN_COMPANION_CHAT, now, 3);
        assertThat(relevant).extracting(RetrievedMemory::id).contains(hospitalId);
        assertThat(relevant).extracting(RetrievedMemory::text)
            .anyMatch(value -> value.contains("医院"))
            .noneMatch(value -> value.contains("薄雾树林") || value.contains("淡蓝光") || value.contains("小脚印"));
        String plan = jdbc.queryForObject("SELECT CAST(structured_content AS CHAR) FROM pet_memory WHERE id=?", String.class, hospitalId);
        assertThat(plan).contains("COMPLETED").contains("completedAt");
    }

    @Test
    void dismissingFollowUpDoesNotInventPlanCompletion() {
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,valid_from,valid_until,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'USER_UPCOMING_EVENT','JOB_INTERVIEW',JSON_OBJECT('summary','明天面试','eventDate','2026-08-05','eventStatus','UPCOMING'),85,1,'ACTIVE',?,?,JSON_ARRAY('面试'),'IT:DISMISS:PLAN',1)",
            petId, now.minusDays(1), now.plusDays(2));
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,valid_from,valid_until,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'OPEN_TOPIC','JOB_INTERVIEW',JSON_OBJECT('title','面试','status','PENDING','eventDate','2026-08-05','dueAt','2026-08-05','followUpWindowEnd','2026-08-07T21:00:00'),85,1,'ACTIVE',?,?,JSON_ARRAY('面试'),'IT:DISMISS:TOPIC',1)",
            petId, now.minusDays(1), now.plusDays(3));
        long topicId = jdbc.queryForObject("SELECT id FROM pet_memory WHERE pet_id=? AND dedup_key='IT:DISMISS:TOPIC'", Long.class, petId);

        assertThat(openTopics.handleUserMessage(petId, 9300, "别再问面试了", now, topicId, true)).isPresent();
        String plan = jdbc.queryForObject("SELECT CAST(structured_content AS CHAR) FROM pet_memory WHERE pet_id=? AND dedup_key='IT:DISMISS:PLAN'", String.class, petId);
        assertThat(plan).contains("UPCOMING").doesNotContain("COMPLETED", "completedAt");
    }

    @Test
    void interviewResultQuestionDoesNotInventSuccess() {
        jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,valid_from,valid_until,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'USER_UPCOMING_EVENT','JOB_INTERVIEW',JSON_OBJECT('summary','今天面试','eventDate','2026-08-04','eventStatus','UPCOMING'),85,1,'ACTIVE',?,?,JSON_ARRAY('面试'),'IT:QUESTION:PLAN',1)",
            petId, now.minusDays(1), now.plusDays(2));

        assertThat(userEventFollowups.handleFeedback(petId, 9400, "面试通过了吗？", now)).isEmpty();
        String plan = jdbc.queryForObject("SELECT CAST(structured_content AS CHAR) FROM pet_memory WHERE pet_id=? AND dedup_key='IT:QUESTION:PLAN'", String.class, petId);
        assertThat(plan).contains("UPCOMING").doesNotContain("SUCCEEDED", "COMPLETED", "resolvedAt");
    }

    @Test
    void unsupportedCapabilityCreatesNoBusinessSideEffect() {
        Integer memoryBefore = jdbc.queryForObject("SELECT COUNT(*) FROM pet_memory WHERE pet_id=?", Integer.class, petId);
        Integer careBefore = jdbc.queryForObject("SELECT COUNT(*) FROM pet_care_interaction WHERE pet_id=?", Integer.class, petId);
        Integer versionBefore = jdbc.queryForObject("SELECT version FROM pet_state WHERE pet_id=?", Integer.class, petId);
        ActionResult result = actions.execute(reality("NONE", "HOME_IDLE"), "一分钟后提醒我", 9003).orElseThrow();
        assertThat(result.status()).isEqualTo(ActionStatus.UNSUPPORTED);
        assertThat(result.userSafeMessageHint()).contains("不能创建真的闹钟").doesNotContain("设置好了");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pet_memory WHERE pet_id=?", Integer.class, petId)).isEqualTo(memoryBefore);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pet_care_interaction WHERE pet_id=?", Integer.class, petId)).isEqualTo(careBefore);
        assertThat(jdbc.queryForObject("SELECT version FROM pet_state WHERE pet_id=?", Integer.class, petId)).isEqualTo(versionBefore);
    }

    @Test
    void templateModePersistsControlledFallbackAndConsumesOneQuota() {
        String requestId = "template-fallback-" + petId;

        var reply = generalReplies.reply(petNo,
            new PetReplyRequest("在吗？", requestId, "GENERAL_CHAT"));

        assertThat(reply.reply()).isNotBlank();
        assertThat(reply.generationStatus()).isEqualTo("FALLBACK");
        assertThat(reply.model()).isEqualTo("template");
        assertThat(reply.chatPolicy()).isNotNull();
        assertThat(reply.chatPolicy().dailyUsed()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pet_chat_message WHERE pet_id=? AND role IN ('USER','PET')",
            Integer.class, petId)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT usage_status FROM chat_usage_record WHERE pet_id=? AND request_id=?",
            String.class, petId, requestId)).isEqualTo("CONSUMED");
    }

    @Test
    void duplicateReplyUsesExactCorrelationDespiteInterveningProactiveMessage() {
        String requestId = "duplicate-" + petId;
        jdbc.update("INSERT INTO pet_chat_session(pet_id,session_no) VALUES (?,?)", petId, "IT_SESSION_" + petId);
        long sessionId = jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE pet_id=?", Long.class, petId);
        jdbc.update("INSERT INTO pet_chat_message(session_id,pet_id,request_id,role,content,message_type) VALUES (?,?,?,'USER','原始问题','NORMAL')",
            sessionId, petId, requestId);
        long userMessageId = jdbc.queryForObject("SELECT id FROM pet_chat_message WHERE pet_id=? AND request_id=?",
            Long.class, petId, requestId);
        jdbc.update("INSERT INTO pet_chat_message(session_id,pet_id,role,content,message_type) VALUES (?,?,'PET','中间主动消息','PROACTIVE')",
            sessionId, petId);
        jdbc.update("INSERT INTO pet_chat_message(session_id,pet_id,reply_to_message_id,role,content,message_type,structured_metadata_json) VALUES (?,?,?,'PET','精确回复','NORMAL',JSON_OBJECT('generationStatus','SUCCESS'))",
            sessionId, petId, userMessageId);

        var draft = generalReplies.prepare(petNo,
            new PetReplyRequest("原始问题", requestId, "GENERAL_CHAT"));

        assertThat(draft.completed()).isNotNull();
        assertThat(draft.completed().reply()).isEqualTo("精确回复");
    }

    @Test
    void stalePendingNormalizesReplyAndRepairsQuotaReservation() {
        String requestId = "stale-" + petId;
        var first = generalReplies.prepare(petNo,
            new PetReplyRequest("我今天想和你待一会儿", requestId, "GENERAL_CHAT"));
        assertThat(first.completed()).isNull();
        long userMessageId = jdbc.queryForObject(
            "SELECT id FROM pet_chat_message WHERE pet_id=? AND request_id=? AND role='USER'",
            Long.class, petId, requestId);
        jdbc.update("UPDATE pet_chat_message SET created_at=DATE_SUB(NOW(3),INTERVAL 5 MINUTE) WHERE pet_id=? AND request_id=?",
            petId, "AI_REPLY:" + userMessageId);

        var recovered = generalReplies.prepare(petNo,
            new PetReplyRequest("我今天想和你待一会儿", requestId, "GENERAL_CHAT"));

        assertThat(recovered.completed()).isNotNull();
        assertThat(recovered.completed().generationStatus()).isEqualTo("FALLBACK");
        assertThat(jdbc.queryForObject("SELECT usage_status FROM chat_usage_record WHERE pet_id=? AND request_id=?",
            String.class, petId, requestId)).isEqualTo("RELEASED");
    }

    @Test
    void multipleMemoryMatchesRequireClarificationWithoutMutation() {
        for (int index = 0; index < 3; index++) {
            jdbc.update("INSERT INTO pet_memory(pet_id,memory_type,subject,structured_content,importance,confidence,memory_status,recall_tags,dedup_key,is_user_confirmed) VALUES (?,'USER_FACT',?,JSON_OBJECT('summary',?),80,1,'ACTIVE',JSON_ARRAY('工作'),?,1)",
                petId, "USER_WORK_" + index, "工作记忆" + index, "IT:WORK:" + index);
        }

        ActionResult result = actions.execute(reality("NONE", "HOME_IDLE"), "忘掉工作", 9500).orElseThrow();

        assertThat(result.status()).isEqualTo(ActionStatus.MISSING_INFORMATION);
        assertThat(result.factsAfterAction()).containsKey("candidateMemoryIds");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pet_memory WHERE pet_id=? AND memory_status='ACTIVE' AND subject LIKE 'USER_WORK_%'",
            Integer.class, petId)).isEqualTo(3);
    }

    @Test
    void completedEventReadIsOwnedAndIdempotent() {
        long definitionId = jdbc.queryForObject(
            "SELECT id FROM event_definition WHERE event_id='D01_FOREST_BLUE_LIGHT' AND version=1", Long.class);
        jdbc.update("INSERT INTO pet_event_record(pet_id,event_definition_id,event_id,event_version,chapter_id,chapter_cycle,status,trigger_time,completed_at,structured_result_json,idempotency_key) VALUES (?,?,'D01_FOREST_BLUE_LIGHT',1,'CHAPTER_01',1,'COMPLETED',?,?,CAST('{}' AS JSON),?)",
            petId, definitionId, now.minusHours(1), now, "IT:READ:" + petId);
        long recordId = jdbc.queryForObject("SELECT id FROM pet_event_record WHERE pet_id=? AND idempotency_key=?",
            Long.class, petId, "IT:READ:" + petId);

        var first = petService.markEventResultRead(petNo, recordId);
        var second = petService.markEventResultRead(petNo, recordId);

        assertThat(first.resultReadAt()).isNotNull();
        assertThat(second.resultReadAt()).isEqualTo(first.resultReadAt());
    }

    @Test
    void currentMoodAndExplicitEventRemainIndependentWithUnreadCompletedEvent() {
        jdbc.update("UPDATE pet_state SET current_status='HOME_IDLE_AFTER_EVENT',current_location='LAKE_HOUSE',current_action='IDLE',mood=59 WHERE pet_id=?", petId);
        long definitionId = jdbc.queryForObject(
            "SELECT id FROM event_definition WHERE event_id='D02_INJURED_XIAOLING' AND version=1", Long.class);
        jdbc.update("INSERT INTO pet_event_record(pet_id,event_definition_id,event_id,event_version,chapter_id,chapter_cycle,status,trigger_time,completed_at,pet_decision,structured_result_json,idempotency_key,result_read_at) VALUES (?,?,'D02_INJURED_XIAOLING',1,'CHAPTER_01',1,'COMPLETED',?,?, 'RESCUE_HOME',JSON_OBJECT('phase','COMPLETED','decision','RESCUE_HOME','npcStatus','RECOVERING_AT_HOME','npcLocation','LAKE_HOUSE','facts',JSON_ARRAY('XIAOLING_BROUGHT_HOME','XIAOLING_RESTING_AT_HOME')),?,NULL)",
            petId, definitionId, now.minusHours(2), now.minusHours(1), "IT:ROUTE:" + petId);
        long eventRecordId = jdbc.queryForObject(
            "SELECT id FROM pet_event_record WHERE pet_id=? AND idempotency_key=?", Long.class,
            petId, "IT:ROUTE:" + petId);
        jdbc.update("INSERT INTO pet_chat_session(pet_id,session_no) VALUES (?,?)", petId, "IT_ROUTE_SESSION_" + petId);
        long sessionId = jdbc.queryForObject("SELECT id FROM pet_chat_session WHERE pet_id=? AND session_no=?",
            Long.class, petId, "IT_ROUTE_SESSION_" + petId);
        jdbc.update("INSERT INTO pet_chat_message(session_id,pet_id,related_event_record_id,role,content,message_type) VALUES (?,?,?,'PET','我回来了。小翎现在正在安静休息。','PROACTIVE')",
            sessionId, petId, eventRecordId);

        var firstMood = generalReplies.reply(petNo,
            new PetReplyRequest("你现在心情怎么样？", "it-mood-1-" + petId, "GENERAL_CHAT"));
        var event = generalReplies.reply(petNo,
            new PetReplyRequest("后来怎么样了？", "it-event-" + petId, "EVENT_QUICK_QUESTION",
                eventRecordId, null, null, null, null));
        var specificEvent = generalReplies.reply(petNo,
            new PetReplyRequest("小翎现在怎么样？", "it-event-specific-" + petId, "EVENT_QUICK_QUESTION",
                eventRecordId, null, null, null, null));
        var secondMood = generalReplies.reply(petNo,
            new PetReplyRequest("你现在心情怎么样？", "it-mood-2-" + petId, "GENERAL_CHAT"));

        assertThat(firstMood.reply()).contains("心情").doesNotContain("小翎");
        assertThat(event.reply()).contains("小翎");
        assertThat(specificEvent.reply()).contains("小翎", "休息").doesNotContain("我回来了");
        assertThat(secondMood.reply()).contains("心情").doesNotContain("小翎");
        assertThat(jdbc.queryForObject("SELECT result_read_at FROM pet_event_record WHERE id=?",
            LocalDateTime.class, eventRecordId)).isNull();
        assertThat(replyDecision("it-mood-1-" + petId, "selectedRoute")).isEqualTo("CURRENT_REALITY");
        assertThat(replyDecision("it-mood-1-" + petId, "hardFactType")).isEqualTo("MOOD");
        assertThat(replyDecision("it-mood-1-" + petId, "selectedEventRecordId")).isNull();
        assertThat(replyDecision("it-event-" + petId, "selectedRoute")).isEqualTo("EVENT_FACT");
        assertThat(replyDecision("it-event-" + petId, "selectedEventRecordId")).isEqualTo(String.valueOf(eventRecordId));
        assertThat(replyDecision("it-mood-2-" + petId, "selectedRoute")).isEqualTo("CURRENT_REALITY");
        assertThat(replyDecision("it-mood-2-" + petId, "hardFactType")).isEqualTo("MOOD");
        assertThat(replyDecision("it-mood-2-" + petId, "selectedEventRecordId")).isNull();
    }

    private RealitySnapshot reality(String outing, String phase) {
        String location = jdbc.queryForObject("SELECT current_location FROM pet_state WHERE pet_id=?", String.class, petId);
        String action = jdbc.queryForObject("SELECT current_action FROM pet_state WHERE pet_id=?", String.class, petId);
        LocalDateTime expected = jdbc.query("SELECT state_expected_end_at FROM pet_state WHERE pet_id=?",
            (rs, row) -> rs.getTimestamp(1) == null ? null : rs.getTimestamp(1).toLocalDateTime(), petId).getFirst();
        return new RealitySnapshot(petId, petNo, "团子", "CAT", "{}", location, action, 50,
            false, outing, expected, null, phase, "NONE".equals(outing), "NEW_COMPANION", now,
            ZoneId.of("Asia/Shanghai"), java.util.Map.of("location", Freshness.REALTIME,
                "activeEvent", Freshness.RECENT));
    }

    private int activeTopicCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM pet_memory WHERE pet_id=? AND memory_type='OPEN_TOPIC' AND memory_status='ACTIVE'", Integer.class, petId);
    }

    private String replyDecision(String requestId, String field) {
        return jdbc.queryForObject("SELECT JSON_UNQUOTE(JSON_EXTRACT(p.structured_metadata_json,?)) FROM pet_chat_message u JOIN pet_chat_message p ON p.reply_to_message_id=u.id AND p.role='PET' WHERE u.pet_id=? AND u.request_id=?",
            String.class, "$.chatDecision." + field, petId, requestId);
    }
}

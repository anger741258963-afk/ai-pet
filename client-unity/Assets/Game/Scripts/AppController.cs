using System;
using System.Collections;
using System.IO;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace VirtualAIPet
{
    public sealed partial class AppController : MonoBehaviour
    {
        [Header("Pet models from Assets/ThirdParty")]
        public GameObject catPrefab;
        public GameObject dogPrefab;
        [Header("Project-side animation controllers")]
        public RuntimeAnimatorController catAnimatorController;
        public RuntimeAnimatorController dogAnimatorController;

        private static readonly Color Ink = UiDesignTokens.TextPrimary;
        private static readonly Color Pine = UiDesignTokens.PrimaryAction;
        private static readonly Color Mint = UiDesignTokens.Status;
        private static readonly Color Cream = UiDesignTokens.BackgroundPrimary;
        private static readonly Color Paper = UiDesignTokens.SurfacePrimary;
        private static readonly Color Coral = UiDesignTokens.Accent;
        private static readonly Color Gold = Hex("E6B85C");
        private static readonly Color Fog = UiDesignTokens.SecondaryAction;

        private PetApiClient api;
        private Canvas canvas;
        private RectTransform screen;
        private Text connectionText;
        private Font font;
        private GameObject activePet;
        private PetAnimationController petAnimation;
        private Camera presentationCamera;
        private GameObject worldEnvironment;
        private bool adoptionPreview;
        private RectTransform speciesSelector;
        private InputField adoptionNameInput;
        private Button adoptionConfirmButton;
        private Text adoptionValidationText;
        private bool adoptionNameTouched;
        private string selectedSpecies = "CAT";
        private string userNo;
        private string petNo;
        private PetView pet;
        private StateView state;
        private EventView currentEvent;
        private DiarySummaryView latestDiary;
        private DiarySummaryView[] diaryItems = Array.Empty<DiarySummaryView>();
        private DiaryDetailView currentDiary;
        private ProgressView progress;
        private AiStatusView aiStatus;
        private PetReplyView latestReply;
        private ChatHistoryView chatHistory;
        private bool busy;
        private bool chatPageActive;
        private InputField chatComposer;
        private string failedChatMessage;
        private UiFeedbackAudio feedbackAudio;

        private void Awake()
        {
            Application.runInBackground = true;
            Application.targetFrameRate = 60;
            Screen.orientation = ScreenOrientation.Portrait;
            api = gameObject.AddComponent<PetApiClient>();
            feedbackAudio = gameObject.AddComponent<UiFeedbackAudio>();
            BuildCanvas();
        }

        private void Start()
        {
            Debug.Log("Virtual AI Pet app started. Visual QA=" +
                Array.Exists(Environment.GetCommandLineArgs(), argument => argument == "-visualQa"));
            ShowLoading("正在点亮湖边小屋…");
            if (Array.Exists(Environment.GetCommandLineArgs(), argument => argument == "-visualQa"))
                StartCoroutine(RunVisualQa());
            else if (Array.Exists(Environment.GetCommandLineArgs(), argument => argument == "-mockPasswordLogin"))
                ShowMockPasswordLogin();
            else
                ShowLoginChoice();
        }

        private IEnumerator RunVisualQa()
        {
            string output = Path.Combine(Application.dataPath, "../VisualQA");
            string requestedResolution = null;
            bool memoryRecallQa = false;
            bool outingQa = false;
            bool outingReturnQa = false;
            bool aiChatQa = false;
            bool diaryQa = false;
            bool xiaolingQa = false;
            bool xiaolingDepartureQa = false;
            bool blueThreadQa = false;
            bool adoptionQa = false;
            bool petAnimationQa = false;
            bool homeQa = false;
            bool chatQa = false;
            bool diaryUiQa = false;
            bool stateUiQa = false;
            bool eventUiQa = false;
            bool loginUiQa = false;
            foreach (string argument in Environment.GetCommandLineArgs())
            {
                if (argument.StartsWith("-qaOutput=")) output = argument.Substring("-qaOutput=".Length);
                if (argument.StartsWith("-qaSpecies=")) selectedSpecies = argument.Substring("-qaSpecies=".Length).ToUpperInvariant();
                if (argument.StartsWith("-qaResolution=")) requestedResolution = argument.Substring("-qaResolution=".Length);
                if (argument == "-qaMemoryRecall") memoryRecallQa = true;
                if (argument == "-qaOuting") outingQa = true;
                if (argument == "-qaOutingReturn") outingReturnQa = true;
                if (argument == "-qaAiChat") aiChatQa = true;
                if (argument == "-qaDiary") diaryQa = true;
                if (argument == "-qaXiaoling") xiaolingQa = true;
                if (argument == "-qaXiaolingDeparture") xiaolingDepartureQa = true;
                if (argument == "-qaBlueThread") blueThreadQa = true;
                if (argument == "-qaAdoption") adoptionQa = true;
                if (argument == "-qaPetAnimation") petAnimationQa = true;
                if (argument == "-qaHome") homeQa = true;
                if (argument == "-qaChat") chatQa = true;
                if (argument == "-qaDiaryUi") diaryUiQa = true;
                if (argument == "-qaStateUi") stateUiQa = true;
                if (argument == "-qaEventUi") eventUiQa = true;
                if (argument == "-qaLoginUi") loginUiQa = true;
            }
            Directory.CreateDirectory(output);
            if (TryApplyQaResolution(requestedResolution))
            {
                // Standalone Player applies a requested window size asynchronously on macOS.
                // Let the resize settle before any UI fixture renders or captures a frame.
                yield return new WaitForSeconds(0.35f);
                yield return new WaitForEndOfFrame();
            }
            Debug.Log("Visual QA output: " + output);
            PlayerPrefs.DeleteKey("virtual_pet_pet_no");
            PlayerPrefs.SetString("virtual_pet_device_id", "visual-qa-" + DateTime.UtcNow.ToString("yyyyMMddHHmmssfff"));

            if (petAnimationQa)
            {
                yield return RunPetAnimationVisualQa(output);
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (homeQa)
            {
                yield return RunHomeVisualQa(output);
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (chatQa)
            {
                yield return RunChatVisualQa(output);
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (diaryUiQa)
            {
                yield return RunDiaryVisualQa(output);
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (stateUiQa)
            {
                yield return RunStateVisualQa(output);
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (eventUiQa)
            {
                yield return RunEventVisualQa(output);
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (loginUiQa)
            {
                yield return RunLoginVisualQa(output);
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (adoptionQa)
            {
                yield return Login();
                yield return new WaitForSeconds(0.6f);
                yield return Capture(output, "01-adoption-empty-safe-area.png");
                adoptionNameInput.Select();
                adoptionNameInput.ActivateInputField();
                yield return new WaitForEndOfFrame();
                yield return Capture(output, "02-adoption-input-focus.png");
                adoptionNameInput.text = "栗子";
                yield return Capture(output, "03-adoption-name-valid.png");
                adoptionNameInput.text = "这是一个明显超过十六个字符限制的宠物名字";
                yield return Capture(output, "04-adoption-name-too-long.png");
                adoptionNameInput.text = "栗子";
                ShowAdoptionSubmittingPreview();
                yield return Capture(output, "05-adoption-submitting.png");
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (memoryRecallQa)
            {
                yield return SetDevClock("2026-07-11T10:00:00+08:00");
                yield return Login();
                yield return Capture(output, "01-adoption.png");
                yield return AdoptRequestRoutine(selectedSpecies == "DOG" ? "来福" : "小满");
                yield return Capture(output, "02-home-today.png");
                yield return SubmitReplyRoutine("我明天要面试，有点紧张。");
                yield return Capture(output, "03-after-message.png");
                yield return SetDevClock("2026-07-12T08:10:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "04-proactive-home.png");
                yield return api.Get<ChatHistoryView>("/pets/" + petNo + "/chat/history", value => chatHistory = value,
                    error => Debug.LogWarning(error));
                ShowHome();
                yield return Capture(output, "05-history-backed-home.png");
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (outingQa)
            {
                yield return SetDevClock("2026-07-11T10:00:00+08:00");
                yield return Login();
                yield return Capture(output, "01-adoption.png");
                yield return AdoptRequestRoutine(selectedSpecies == "DOG" ? "来福" : "小满");
                yield return Capture(output, "02-outing-proposal.png");
                yield return SubmitReplyRoutine("可以去，但别走太远");
                yield return Capture(output, "03-outing-state.png");
                yield return SubmitReplyRoutine("你发现什么了吗？");
                yield return Capture(output, "04-outing-chat.png");
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (outingReturnQa)
            {
                yield return SetDevClock("2026-07-11T10:00:00+08:00");
                yield return Login();
                yield return Capture(output, "01-adoption.png");
                yield return AdoptRequestRoutine(selectedSpecies == "DOG" ? "来福" : "小满");
                yield return Capture(output, "02-outing-proposal.png");
                yield return SubmitReplyRoutine("可以去，但别走太远");
                yield return Capture(output, "03-outing-state.png");
                yield return SetDevClock("2026-07-11T12:01:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "04-return-home.png");
                yield return SubmitReplyRoutine("你是不是见到狐狸了？");
                yield return Capture(output, "05-return-follow-up.png");
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (aiChatQa)
            {
                yield return Login();
                yield return Capture(output, "01-adoption.png");
                yield return AdoptRequestRoutine(selectedSpecies == "DOG" ? "来福" : "小满");
                yield return Capture(output, "02-home.png");
                yield return SubmitReplyRoutine("今天工作特别累");
                yield return Capture(output, "03-provider-tired.png");
                yield return SubmitReplyRoutine("今天有件开心的事");
                yield return Capture(output, "04-provider-happy.png");
                yield return SubmitReplyRoutine("你是不是在树林里遇见狐狸了？");
                yield return Capture(output, "05-fact-route.png");
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (diaryQa)
            {
                yield return SetDevClock("2026-07-11T10:00:00+08:00");
                yield return Login();
                yield return Capture(output, "01-adoption.png");
                yield return AdoptRequestRoutine(selectedSpecies == "DOG" ? "来福" : "小满");
                yield return SubmitReplyRoutine("我今天要面试，有点紧张");
                yield return SubmitReplyRoutine("可以去，但别走太远");
                yield return SetDevClock("2026-07-11T12:01:00+08:00");
                yield return LoadHome();
                yield return SubmitReplyRoutine("面试结束了，感觉还不错");
                yield return SetDevClock("2026-07-11T21:05:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "02-home-diary-entry.png");
                ShowDiaryList();
                yield return Capture(output, "03-diary-list.png");
                yield return LoadDiaryDetail("2026-07-11");
                yield return Capture(output, "04-diary-detail.png");
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (xiaolingQa)
            {
                yield return SetDevClock("2026-07-11T10:00:00+08:00");
                yield return Login();
                yield return Capture(output, "01-adoption.png");
                yield return AdoptRequestRoutine(selectedSpecies == "DOG" ? "来福" : "小满");
                yield return SubmitReplyRoutine("可以去，但别走太远");
                yield return SetDevClock("2026-07-11T12:01:00+08:00");
                yield return LoadHome();
                yield return SetDevClock("2026-07-12T09:00:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "02-d02-discovery-outing.png");
                yield return SetDevClock("2026-07-12T10:01:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "03-d02-discovery-return.png");
                yield return SubmitReplyRoutine("把它带回来照顾吧");
                yield return Capture(output, "04-d02-help-outing.png");
                yield return SetDevClock("2026-07-12T11:02:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "05-d02-final-return.png");
                yield return SubmitReplyRoutine("小翎已经好了吗？");
                yield return Capture(output, "06-d02-fact-follow-up.png");
                yield return SetDevClock("2026-07-12T21:05:00+08:00");
                yield return LoadHome();
                ShowDiaryList();
                yield return Capture(output, "07-d02-diary-list.png");
                yield return LoadDiaryDetail("2026-07-12");
                yield return Capture(output, "08-d02-diary-detail.png");
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (xiaolingDepartureQa)
            {
                yield return SetDevClock("2026-07-11T10:00:00+08:00");
                yield return Login();
                yield return Capture(output, "01-adoption.png");
                yield return AdoptRequestRoutine(selectedSpecies == "DOG" ? "来福" : "小满");
                yield return SubmitReplyRoutine("可以去，但别走太远");
                yield return SetDevClock("2026-07-11T12:01:00+08:00");
                yield return LoadHome();
                yield return SetDevClock("2026-07-12T09:00:00+08:00");
                yield return LoadHome();
                yield return SetDevClock("2026-07-12T10:01:00+08:00");
                yield return LoadHome();
                yield return SubmitReplyRoutine("把它带回来照顾吧");
                yield return SetDevClock("2026-07-12T11:02:00+08:00");
                yield return LoadHome();
                yield return SetDevClock("2026-07-14T09:00:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "02-d03-observation.png");
                yield return SetDevClock("2026-07-14T10:01:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "03-d03-awaiting-advice.png");
                yield return SubmitReplyRoutine("让它留在小屋附近");
                yield return Capture(output, "04-d03-action.png");
                yield return SetDevClock("2026-07-14T11:02:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "05-d03-return.png");
                yield return SubmitReplyRoutine("小翎现在在哪里？");
                yield return Capture(output, "06-d03-fact-follow-up.png");
                yield return SetDevClock("2026-07-14T21:05:00+08:00");
                yield return LoadHome();
                ShowDiaryList();
                yield return Capture(output, "07-d03-diary-list.png");
                yield return LoadDiaryDetail("2026-07-14");
                yield return Capture(output, "08-d03-diary-detail.png");
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            if (blueThreadQa)
            {
                yield return SetDevClock("2026-07-11T10:00:00+08:00");
                yield return Login();
                yield return Capture(output, "01-adoption.png");
                yield return AdoptRequestRoutine(selectedSpecies == "DOG" ? "来福" : "小满");
                yield return SubmitReplyRoutine("可以去，但别走太远");
                yield return SetDevClock("2026-07-11T12:01:00+08:00");
                yield return LoadHome();
                yield return SetDevClock("2026-07-12T09:00:00+08:00");
                yield return LoadHome();
                yield return SetDevClock("2026-07-12T10:01:00+08:00");
                yield return LoadHome();
                yield return SubmitReplyRoutine("把它带回来照顾吧");
                yield return SetDevClock("2026-07-12T11:02:00+08:00");
                yield return LoadHome();
                yield return SetDevClock("2026-07-14T09:00:00+08:00");
                yield return LoadHome();
                yield return SetDevClock("2026-07-14T10:01:00+08:00");
                yield return LoadHome();
                yield return SubmitReplyRoutine("让它留在小屋附近");
                yield return SetDevClock("2026-07-14T11:02:00+08:00");
                yield return LoadHome();
                yield return SetDevClock("2026-07-16T09:00:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "02-d04-observation.png");
                yield return SetDevClock("2026-07-16T10:01:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "03-d04-awaiting-advice.png");
                yield return SubmitReplyRoutine("顺着线看看通向哪里");
                yield return Capture(output, "04-d04-action.png");
                yield return SetDevClock("2026-07-16T11:02:00+08:00");
                yield return LoadHome();
                yield return Capture(output, "05-d04-return.png");
                yield return SubmitReplyRoutine("淡蓝色的线是什么？");
                yield return Capture(output, "06-d04-fact-follow-up.png");
                yield return SetDevClock("2026-07-16T21:05:00+08:00");
                yield return LoadHome();
                ShowDiaryList();
                yield return Capture(output, "07-d04-diary-list.png");
                yield return LoadDiaryDetail("2026-07-16");
                yield return Capture(output, "08-d04-diary-detail.png");
                Debug.Log("VISUAL_QA_COMPLETE=" + output);
                Application.Quit(0);
                yield break;
            }

            yield return Login();
            yield return Capture(output, "01-adoption.png");
            yield return AdoptRequestRoutine(selectedSpecies == "DOG" ? "来福" : "小满");
            yield return Capture(output, "02-home.png");
            yield return OpenEvent();
            yield return Capture(output, "03-event.png");
            yield return SubmitChoiceRoutine("BE_CAREFUL");
            yield return Capture(output, "04-result.png");
            ShowDiaryList();
            yield return Capture(output, "05-diary.png");
            ShowReply();
            yield return Capture(output, "06-reply.png");
            yield return SubmitReplyRoutine("今天也辛苦啦，我会等你回家。");
            yield return Capture(output, "07-reply-result.png");
            Debug.Log("VISUAL_QA_COMPLETE=" + output);
            Application.Quit(0);
        }

        private IEnumerator RunHomeVisualQa(string output)
        {
            string species = selectedSpecies == "DOG" ? "DOG" : "CAT";
            pet = new PetView { species = species, name = species == "DOG" ? "阿福" : "二白" };
            progress = new ProgressView { currentDay = 1 };
            state = new StateView
            {
                status = "HOME_IDLE", action = "IDLE", location = "LAKE_HOUSE", energy = 92, mood = 72,
                displayState = new DisplayStateView { title = "安静的午后", description = "阳光落在门口，它正陪着你慢慢发呆。" }
            };
            ShowHome();
            yield return Capture(output, "01-home-idle.png");

            state.status = "PREPARING_OUTING";
            state.displayState = new DisplayStateView { title = "正在考虑要不要外出", description = "它望向薄雾树林，好像发现了什么。" };
            state.pendingDecision = new PendingDecisionView
            {
                content = "我想去树林附近看看，你觉得我该怎么做？",
                quickReplies = new[]
                {
                    new QuickReplyView { text = "可以去，但别走太远" }, new QuickReplyView { text = "我陪你一起想想" },
                    new QuickReplyView { text = "今天先在小屋休息吧" }, new QuickReplyView { text = "先观察一下再决定" }
                }
            };
            ShowHome();
            yield return Capture(output, "02-preparing-pending-decision.png");

            state.status = "OUTING";
            state.action = "WALK";
            state.pendingDecision = null;
            state.displayState = new DisplayStateView { title = "正在外出", description = "它正在薄雾树林附近探索，会把看见的事带回来告诉你。" };
            ShowHome();
            yield return Capture(output, "03-outing.png");

            state.status = "HOME_IDLE_AFTER_EVENT";
            state.action = "IDLE";
            state.proactiveMessage = new ProactiveMessageView { type = "EVENT_RETURN", content = "我回来了。树林里有一点淡蓝色的光，我想先和你说说。" };
            state.displayState = new DisplayStateView { title = "已经回家", description = "它带着新的经历回到了湖边小屋。" };
            ShowHome();
            yield return Capture(output, "04-return-proactive-message.png");

            latestReply = new PetReplyView { reply = "你今天也辛苦啦。我会在小屋等你慢慢把心事说完。", remainingReplies = 8 };
            state.proactiveMessage = null;
            state.displayState = new DisplayStateView { title = "想陪你聊聊", description = "这是一段用于检查中文长文本换行和阅读节奏的陪伴文案，它不会覆盖模型，也不会挤压输入区。" };
            ShowHome();
            yield return Capture(output, "05-chat-and-long-text.png");
            InputField input = screen.GetComponentInChildren<InputField>();
            input?.Select();
            input?.ActivateInputField();
            yield return new WaitForEndOfFrame();
            yield return Capture(output, "06-chat-input-focus.png");
            Debug.Log("HOME_QA species=" + species + " safeArea=" + Screen.safeArea + " resolution=" + Screen.width + "x" + Screen.height);
        }

        private static bool TryApplyQaResolution(string requestedResolution)
        {
            if (string.IsNullOrWhiteSpace(requestedResolution)) return false;
            string[] parts = requestedResolution.ToLowerInvariant().Split('x');
            if (parts.Length != 2 || !int.TryParse(parts[0], out int width) || !int.TryParse(parts[1], out int height))
            {
                Debug.LogWarning("Ignoring invalid -qaResolution value: " + requestedResolution);
                return false;
            }
            Screen.SetResolution(width, height, false);
            Debug.Log("QA requested resolution=" + width + "x" + height);
            return true;
        }

        private IEnumerator RunChatVisualQa(string output)
        {
            string species = selectedSpecies == "DOG" ? "DOG" : "CAT";
            pet = new PetView { species = species, name = species == "DOG" ? "阿福" : "二白" };
            state = new StateView { status = "HOME_IDLE", location = "LAKE_HOUSE", displayState = new DisplayStateView { title = "在湖边小屋休息" } };
            chatHistory = new ChatHistoryView { messages = Array.Empty<ChatMessageView>() };
            RenderChatPage();
            yield return Capture(output, "01-chat-empty.png");

            chatHistory.messages = new[]
            {
                new ChatMessageView { messageId = 1, role = "PET", content = "今天的湖面很安静。我把一小段风声留给你。", messageType = "PROACTIVE" },
                new ChatMessageView { messageId = 2, role = "USER", content = "听起来很舒服。你今天过得怎么样？", messageType = "CHAT" },
                new ChatMessageView { messageId = 3, role = "PET", content = "我在门口晒了一会儿太阳，也想起你说过喜欢傍晚的光。", messageType = "CHAT" },
                new ChatMessageView { messageId = 4, role = "USER", content = "那我们晚一点再一起看看湖边吧。", messageType = "CHAT" },
                new ChatMessageView { messageId = 5, role = "PET", content = "好呀。我会先把小屋附近走一遍，回来再慢慢告诉你看见了什么。", messageType = "CHAT" },
                new ChatMessageView { messageId = 6, role = "USER", content = "如果遇到淡蓝色的光，记得不要走太远。", messageType = "CHAT" },
                new ChatMessageView { messageId = 7, role = "PET", content = "我会记得，也会把你的提醒放在心上。", messageType = "CHAT" },
                new ChatMessageView { messageId = 8, role = "PET", content = "刚才有一阵风从树林那边吹来，像是在邀请我过去看看。", messageType = "EVENT_PROPOSAL" }
            };
            RenderChatPage();
            yield return Capture(output, "02-chat-history.png");

            state.pendingDecision = new PendingDecisionView { content = "你觉得我现在该怎么做？", quickReplies = new[] { new QuickReplyView { text = "可以去，但别走太远" }, new QuickReplyView { text = "先回到湖边小屋" } } };
            busy = true;
            RenderChatPage();
            yield return Capture(output, "03-chat-suggestion-sending.png");
            busy = false;
            KeyboardAvoidance.QaInsetOverride = .32f;
            RenderChatPage();
            yield return new WaitForEndOfFrame();
            yield return Capture(output, "04-chat-keyboard-avoidance.png");
            KeyboardAvoidance.QaInsetOverride = -1f;
            Debug.Log("CHAT_QA species=" + species + " safeArea=" + Screen.safeArea + " resolution=" + Screen.width + "x" + Screen.height);
        }

        private IEnumerator RunDiaryVisualQa(string output)
        {
            diaryItems = Array.Empty<DiarySummaryView>();
            latestDiary = null;
            ShowDiaryList();
            yield return Capture(output, "01-diary-empty.png");

            latestDiary = new DiarySummaryView { diaryDate = "2026-07-15", title = "湖边的一点蓝光" };
            diaryItems = new[]
            {
                new DiarySummaryView { diaryDate = "2026-07-15", title = "湖边的一点蓝光", preview = "它把傍晚看见的淡蓝色光，轻轻写进了今天。" },
                new DiarySummaryView { diaryDate = "2026-07-14", title = "一起等风停下来", preview = "你们没有急着出门，只是在小屋里听了一会儿雨。" }
            };
            ShowDiaryList();
            yield return Capture(output, "02-diary-list.png");

            currentDiary = new DiaryDetailView
            {
                diaryDate = "2026-07-15", title = "湖边的一点蓝光", emotion = "CALM",
                content = "傍晚的湖面很安静。它在门口停了一会儿，看见远处像有一点淡蓝色的光。\n\n它没有走得太远，只把这件小事记下来，想着等你有空时慢慢说给你听。\n\n有些经历不需要马上找到答案，先一起记得就很好。"
            };
            ShowDiaryDetail();
            yield return Capture(output, "03-diary-detail-long.png");
            Debug.Log("DIARY_QA safeArea=" + Screen.safeArea + " resolution=" + Screen.width + "x" + Screen.height);
        }

        private IEnumerator RunStateVisualQa(string output)
        {
            ShowLoading("正在点亮湖边小屋…");
            yield return Capture(output, "01-loading.png");

            ShowNetworkError("fixture", () => ShowLoading("正在重新连接…"));
            yield return Capture(output, "02-network-error.png");

            ShowLoading("正在重新连接…");
            Toast("已经回到湖边小屋");
            yield return Capture(output, "03-retry-and-toast.png");
            Debug.Log("STATE_QA safeArea=" + Screen.safeArea + " resolution=" + Screen.width + "x" + Screen.height);
        }

        private IEnumerator RunEventVisualQa(string output)
        {
            string species = selectedSpecies == "DOG" ? "DOG" : "CAT";
            pet = new PetView { species = species, name = species == "DOG" ? "阿福" : "二白" };
            currentEvent = new EventView
            {
                dayIndex = 3,
                title = "林边的淡蓝线索",
                description = "它在树林边看见一条淡蓝色的细线，想先听听你的建议。",
                options = new[]
                {
                    new EventOption { optionId = "A", text = "可以靠近一点，但别走太远" },
                    new EventOption { optionId = "B", text = "先站在原地观察一下" },
                    new EventOption { optionId = "C", text = "今天先回到湖边小屋吧" }
                }
            };
            ShowEvent();
            yield return Capture(output, "01-event-advice.png");

            currentEvent.status = "COMPLETED";
            currentEvent.petDecision = "它先把这条线记在心里";
            currentEvent.resultText = "它没有贸然追过去，而是沿着林边走了一小段，把方向和风声都记了下来。";
            ShowCompletedEvent();
            yield return Capture(output, "02-event-result.png");
            Debug.Log("EVENT_QA species=" + species + " safeArea=" + Screen.safeArea + " resolution=" + Screen.width + "x" + Screen.height);
        }

        private IEnumerator RunLoginVisualQa(string output)
        {
            ShowLoginChoice();
            yield return Capture(output, "01-login-choice.png");
            ShowMockPasswordLogin();
            InputField account = screen.GetComponentInChildren<InputField>();
            account?.Select();
            account?.ActivateInputField();
            yield return new WaitForEndOfFrame();
            yield return Capture(output, "02-local-account-focus.png");
            Debug.Log("LOGIN_QA safeArea=" + Screen.safeArea + " resolution=" + Screen.width + "x" + Screen.height);
        }

        private IEnumerator RunPetAnimationVisualQa(string output)
        {
            string primarySpecies = selectedSpecies == "DOG" ? "DOG" : "CAT";
            string secondarySpecies = primarySpecies == "DOG" ? "CAT" : "DOG";
            ShowAdoption();
            yield return new WaitForSeconds(0.6f);
            yield return Capture(output, "01-adoption-idle.png");

            // Verify that rapid, project-side state changes never move the model root.
            Vector3 originalPosition = activePet == null ? Vector3.zero : activePet.transform.position;
            for (int index = 0; index < 3; index++)
            {
                petAnimation?.PlayWalk();
                yield return new WaitForSeconds(0.15f);
                petAnimation?.PlayRun();
                yield return new WaitForSeconds(0.15f);
                petAnimation?.PlayIdle();
                yield return new WaitForSeconds(0.15f);
            }
            float rapidSwitchDrift = activePet == null ? float.PositiveInfinity
                : Vector3.Distance(originalPosition, activePet.transform.position);
            Debug.Log("PET_ANIMATION_QA rapidSwitchDrift=" + rapidSwitchDrift.ToString("F6"));

            selectedSpecies = secondarySpecies;
            SetAdoptionPresentation(true, secondarySpecies);
            SetModel(secondarySpecies);
            RefreshSpeciesSelector();
            yield return new WaitForSeconds(0.5f);
            yield return Capture(output, "02-species-switch-idle.png");

            selectedSpecies = primarySpecies;
            SetAdoptionPresentation(true, primarySpecies);
            SetModel(primarySpecies);
            RefreshSpeciesSelector();
            yield return new WaitForSeconds(0.5f);
            petAnimation?.PlayCelebrate();
            yield return Capture(output, "03-adoption-jump-start.png");
            yield return new WaitForSeconds(0.6f);
            yield return Capture(output, "04-adoption-returned-idle.png");

            pet = new PetView { species = primarySpecies, name = primarySpecies == "DOG" ? "阿福" : "小满" };
            progress = new ProgressView { currentDay = 1 };
            state = new StateView { status = "HOME_IDLE", action = "IDLE", energy = 90, mood = 70 };
            ShowHome();
            yield return Capture(output, "05-home-idle.png");

            state.status = "OUTING";
            state.action = "WALK";
            ShowHome();
            yield return Capture(output, "06-home-outing-walk.png");

            state.status = "HOME_IDLE_AFTER_EVENT";
            state.action = "IDLE";
            ShowHome();
            yield return Capture(output, "07-home-return-jump.png");
            yield return new WaitForSeconds(0.6f);
            yield return Capture(output, "08-home-returned-idle.png");

            state.status = "HOME_IDLE";
            state.action = "EATING";
            ShowHome();
            yield return Capture(output, "09-home-eating.png");

            Vector3 beforeLongRun = activePet == null ? Vector3.zero : activePet.transform.position;
            petAnimation?.PlayIdle();
            yield return new WaitForSeconds(60f);
            float sixtySecondDrift = activePet == null ? float.PositiveInfinity
                : Vector3.Distance(beforeLongRun, activePet.transform.position);
            Debug.Log("PET_ANIMATION_QA sixtySecondDrift=" + sixtySecondDrift.ToString("F6")
                + " primarySpecies=" + primarySpecies);
            yield return Capture(output, "10-sixty-second-idle.png");
        }

        private IEnumerator SetDevClock(string isoDateTime)
        {
            bool done = false;
            yield return api.Post<DevClockRequest, DevClockRequest>("/dev/clock",
                new DevClockRequest { now = isoDateTime },
                _ => done = true,
                error =>
                {
                    done = true;
                    Debug.LogWarning("Dev clock not available: " + error);
                });
            if (!done) yield break;
        }

        private IEnumerator Capture(string output, string fileName)
        {
            yield return new WaitForEndOfFrame();
            ScreenCapture.CaptureScreenshot(Path.Combine(output, fileName));
            yield return new WaitForSeconds(0.8f);
        }

        private IEnumerator Login()
        {
            string deviceId = PlayerPrefs.GetString("virtual_pet_device_id");
            if (string.IsNullOrEmpty(deviceId))
            {
                deviceId = string.IsNullOrEmpty(SystemInfo.deviceUniqueIdentifier)
                    ? Guid.NewGuid().ToString("N")
                    : SystemInfo.deviceUniqueIdentifier;
                PlayerPrefs.SetString("virtual_pet_device_id", deviceId);
            }

            bool finished = false;
            yield return api.Post<DeviceLoginRequest, UserView>("/auth/device",
                new DeviceLoginRequest { deviceId = deviceId, nickname = "湖边旅人" },
                result =>
                {
                    userNo = result.userNo;
                    api.AccessToken = result.accessToken;
                    PlayerPrefs.SetString("virtual_pet_access_token", result.accessToken ?? "");
                    finished = true;
                    SetConnection(true, "湖边小屋已连接");
                },
                error =>
                {
                    finished = true;
                    ShowNetworkError(error, () => StartCoroutine(Login()));
                });
            if (!finished || string.IsNullOrEmpty(userNo)) yield break;

            petNo = PlayerPrefs.GetString("virtual_pet_pet_no");
            if (string.IsNullOrWhiteSpace(api.AccessToken)) api.AccessToken = PlayerPrefs.GetString("virtual_pet_access_token", "");
            if (string.IsNullOrEmpty(petNo))
            {
                ShowAdoption();
                yield break;
            }
            yield return LoadHome();
        }

        private void ShowLoginChoice()
        {
            ClearScreen();
            SetReadingPresentation();
            Header("湖边小屋", "它会继续过自己的小日子，也会等你回来");
            RectTransform card = Panel(screen, "LoginChoice", new Vector2(.06f, .27f), new Vector2(.94f, .56f), Paper, UiDesignTokens.RadiusXlarge);
            Label(card, "从这里回到它身边", 34, Ink, TextAnchor.MiddleLeft, new Vector2(.08f, .70f), new Vector2(.92f, .89f), FontStyle.Bold);
            Label(card, "快速开始会在这台设备上保留你的陪伴进度。", 21, new Color(Pine.r, Pine.g, Pine.b, .84f), TextAnchor.UpperLeft, new Vector2(.08f, .52f), new Vector2(.92f, .68f), FontStyle.Normal);
            Button(card, "开始陪伴", new Vector2(.08f, .28f), new Vector2(.92f, .45f), Pine, () => StartCoroutine(Login()), 24);
            Button(card, "本地测试账号", new Vector2(.30f, .08f), new Vector2(.70f, .19f), Color.clear, ShowMockPasswordLogin, 18, Pine);
        }

        private void ShowMockPasswordLogin()
        {
            ClearScreen();
            SetReadingPresentation();
            Header("本地测试登录", "仅用于 local/dev 的 mock 账号密码验证");
            RectTransform card = Panel(screen, "MockPasswordLogin", new Vector2(0.06f, 0.22f), new Vector2(0.94f, 0.58f), Paper, 32);
            Label(card, "账号密码测试", 34, Ink, TextAnchor.MiddleLeft, new Vector2(0.07f, 0.77f), new Vector2(0.93f, 0.94f), FontStyle.Bold);
            InputField account = Input(card, "账号：3-32 位字母、数字或下划线", new Vector2(0.07f, 0.56f), new Vector2(0.93f, 0.72f));
            InputField password = Input(card, "密码：至少 4 位", new Vector2(0.07f, 0.35f), new Vector2(0.93f, 0.51f));
            password.contentType = InputField.ContentType.Password;
            InputField nickname = Input(card, "昵称（注册时可选）", new Vector2(0.07f, 0.14f), new Vector2(0.93f, 0.30f));
            account.text = PlayerPrefs.GetString("virtual_pet_mock_account", "");
            Button(card, "登录", new Vector2(0.27f, 0.02f), new Vector2(0.58f, 0.11f), Pine,
                () => StartCoroutine(MockPasswordLogin(account.text, password.text, nickname.text, false)));
            Button(card, "注册并登录", new Vector2(0.62f, 0.02f), new Vector2(0.93f, 0.11f), Coral,
                () => StartCoroutine(MockPasswordLogin(account.text, password.text, nickname.text, true)));
            Button(card, "返回", new Vector2(0.07f, 0.02f), new Vector2(0.22f, 0.11f), Fog, ShowLoginChoice, 20, Ink);
        }

        private IEnumerator MockPasswordLogin(string account, string password, string nickname, bool register)
        {
            if (busy) yield break;
            busy = true;
            ShowLoading(register ? "正在创建测试账号…" : "正在登录测试账号…");
            UserView result = null;
            string errorMessage = null;
            yield return api.Post<MockPasswordRequest, UserView>(register ? "/dev/mock-auth/register" : "/dev/mock-auth/login",
                new MockPasswordRequest { account = account?.Trim(), password = password, nickname = nickname?.Trim() },
                value => result = value, error => errorMessage = error);
            busy = false;
            if (result == null)
            {
                ShowNetworkError(errorMessage, ShowMockPasswordLogin);
                yield break;
            }
            string previous = PlayerPrefs.GetString("virtual_pet_mock_account", "");
            if (!string.Equals(previous, account?.Trim(), StringComparison.OrdinalIgnoreCase)) PlayerPrefs.DeleteKey("virtual_pet_pet_no");
            PlayerPrefs.SetString("virtual_pet_mock_account", account.Trim());
            userNo = result.userNo;
            api.AccessToken = result.accessToken;
            PlayerPrefs.SetString("virtual_pet_access_token", result.accessToken ?? "");
            petNo = PlayerPrefs.GetString("virtual_pet_pet_no", "");
            SetConnection(true, "测试账号已登录");
            if (string.IsNullOrWhiteSpace(petNo)) ShowAdoption(); else yield return LoadHome();
        }

        private IEnumerator LoadHome()
        {
            ShowLoading("正在等它从门口跑来…");
            PetView loadedPet = null;
            string errorMessage = null;
            yield return api.Get<PetView>("/pets/" + petNo, value => loadedPet = value, error => errorMessage = error);
            if (loadedPet == null)
            {
                if (IsLocalDevOwnerTokenEnabled() && errorMessage == "无权访问这只宠物")
                {
                    yield return RecoverLocalDevOwnerToken();
                    if (!string.IsNullOrWhiteSpace(api.AccessToken))
                    {
                        yield return LoadHome();
                        yield break;
                    }
                }
                PlayerPrefs.DeleteKey("virtual_pet_pet_no");
                petNo = null;
                if (!string.IsNullOrEmpty(errorMessage)) SetConnection(false, errorMessage);
                ShowAdoption();
                yield break;
            }
            pet = loadedPet;

            yield return api.Get<StateView>("/pets/" + petNo + "/state", value => state = value, error => errorMessage = error);
            yield return api.Get<ProgressView>("/pets/" + petNo + "/progress", value => progress = value, error => errorMessage = error);
            yield return api.Get<DiaryListView>("/pets/" + petNo + "/diaries",
                value =>
                {
                    diaryItems = value.items ?? Array.Empty<DiarySummaryView>();
                    latestDiary = diaryItems.Length > 0 ? diaryItems[0] : null;
                },
                error => errorMessage = error);
            yield return api.Get<AiStatusView>("/ai/status", value => aiStatus = value,
                error => errorMessage = error);
            yield return api.Get<ChatHistoryView>("/pets/" + petNo + "/chat/history", value => chatHistory = value,
                error => errorMessage = error);
            if (!string.IsNullOrEmpty(errorMessage)) SetConnection(false, errorMessage);
            latestReply = null;
            ShowHome();
        }

        private static bool IsLocalDevOwnerTokenEnabled()
        {
            return Array.Exists(Environment.GetCommandLineArgs(), argument => argument == "-localDevOwnerToken");
        }

        private IEnumerator RecoverLocalDevOwnerToken()
        {
            string recovered = null;
            yield return api.Post<object, DevOwnerTokenView>("/dev/auth/pets/" + petNo + "/owner-token", new object(),
                value => recovered = value?.accessToken,
                error => Debug.LogWarning("Local dev owner token unavailable: " + error));
            if (string.IsNullOrWhiteSpace(recovered)) yield break;
            api.AccessToken = recovered;
            PlayerPrefs.SetString("virtual_pet_access_token", recovered);
            SetConnection(true, "已使用本地测试宠物令牌");
        }

        private void ShowAdoption()
        {
            ClearScreen();
            if (selectedSpecies != "CAT" && selectedSpecies != "DOG") selectedSpecies = "CAT";
            adoptionPreview = true;
            SetAdoptionPresentation(true, selectedSpecies);
            SetModel(selectedSpecies);
            ShowAdoptionHeader();

            RectTransform card = Panel(screen, "AdoptionPanel", new Vector2(0.055f, 0.025f), new Vector2(0.945f, 0.345f), Paper, 22);
            Label(card, "选择想一起生活的伙伴", 25, Ink, TextAnchor.MiddleLeft,
                new Vector2(0.07f, 0.835f), new Vector2(0.93f, 0.97f), FontStyle.Normal);

            speciesSelector = Panel(card, "SpeciesSelector", new Vector2(0.07f, 0.625f), new Vector2(0.93f, 0.80f), Fog, 14);
            Button cat = Button(speciesSelector, "猫咪", new Vector2(0.01f, 0.08f), new Vector2(0.495f, 0.92f),
                selectedSpecies == "CAT" ? Pine : Fog, () => SelectSpecies("CAT"), 27,
                selectedSpecies == "CAT" ? Color.white : Ink);
            Button dog = Button(speciesSelector, "小狗", new Vector2(0.505f, 0.08f), new Vector2(0.99f, 0.92f),
                selectedSpecies == "DOG" ? Pine : Fog, () => SelectSpecies("DOG"), 27,
                selectedSpecies == "DOG" ? Color.white : Ink);
            cat.name = "CatButton";
            dog.name = "DogButton";

            Label(card, "给它取个名字", 29, Ink, TextAnchor.MiddleLeft,
                new Vector2(0.07f, 0.485f), new Vector2(0.93f, 0.61f), FontStyle.Bold);
            adoptionNameInput = AdoptionNameInput(card, "输入名字，例如：栗子", new Vector2(0.07f, 0.285f), new Vector2(0.93f, 0.47f));
            adoptionNameInput.text = PlayerPrefs.GetString("virtual_pet_draft_name", "");
            adoptionNameInput.onValueChanged.AddListener(_ => UpdateAdoptionControls());
            adoptionValidationText = Label(card, "", 19, Coral, TextAnchor.MiddleLeft,
                new Vector2(0.075f, 0.225f), new Vector2(0.925f, 0.285f), FontStyle.Normal);
            adoptionConfirmButton = Button(card, "确认领养", new Vector2(0.07f, 0.055f), new Vector2(0.93f, 0.19f), Pine,
                () => Adopt(adoptionNameInput.text), 27);
            adoptionConfirmButton.name = "AdoptButton";
            UpdateAdoptionControls();
            RefreshSpeciesSelector();
        }

        private void SelectSpecies(string species)
        {
            if (species != "CAT" && species != "DOG") return;
            feedbackAudio?.PlaySelect(species == "DOG");
            if (species == selectedSpecies)
            {
                petAnimation?.PlayCelebrate();
                RefreshSpeciesSelector();
                return;
            }
            selectedSpecies = species;
            SetAdoptionPresentation(true, species);
            SetModel(species);
            RefreshSpeciesSelector();
        }

        private void RefreshSpeciesSelector()
        {
            if (speciesSelector == null) return;
            RefreshSpeciesButton("CatButton", selectedSpecies == "CAT");
            RefreshSpeciesButton("DogButton", selectedSpecies == "DOG");
        }

        private void RefreshSpeciesButton(string name, bool selected)
        {
            Transform button = speciesSelector.Find(name);
            if (button == null) return;
            Image image = button.GetComponent<Image>();
            Text label = button.Find("Label")?.GetComponent<Text>();
            if (image != null) image.color = selected ? Pine : Fog;
            if (label != null)
            {
                label.color = selected ? Color.white : Ink;
                string speciesName = name == "CatButton" ? "猫咪" : "小狗";
                label.text = selected ? "✓  " + speciesName : speciesName;
            }
        }

        private void Adopt(string petName)
        {
            if (busy) return;
            petName = petName?.Trim();
            if (string.IsNullOrEmpty(petName))
            {
                adoptionNameTouched = true;
                UpdateAdoptionControls();
                return;
            }
            if (petName.Length > 16)
            {
                adoptionNameTouched = true;
                UpdateAdoptionControls();
                return;
            }
            PlayerPrefs.SetString("virtual_pet_draft_name", petName);
            busy = true;
            UpdateAdoptionControls();
            StartCoroutine(AdoptRequestRoutine(petName));
        }

        private IEnumerator AdoptRequestRoutine(string petName)
        {
            ShowLoading("正在领养…");
            PetView adopted = null;
            string errorMessage = null;
            yield return api.Post<AdoptRequest, PetView>("/pets/adopt",
                new AdoptRequest { userNo = userNo, species = selectedSpecies, name = petName },
                value => adopted = value, error => errorMessage = error);
            busy = false;
            if (adopted == null)
            {
                ShowNetworkError(errorMessage, ShowAdoption);
                yield break;
            }
            pet = adopted;
            petNo = adopted.petNo;
            PlayerPrefs.SetString("virtual_pet_pet_no", petNo);
            PlayerPrefs.DeleteKey("virtual_pet_draft_name");
            yield return LoadHome();
        }

        private void UpdateAdoptionControls()
        {
            if (adoptionNameInput == null || adoptionConfirmButton == null) return;
            string name = adoptionNameInput.text?.Trim() ?? "";
            string validation = name.Length > 16 ? "名字最多 16 个字符，留一点空间给它的小日子。"
                : string.IsNullOrEmpty(name) && adoptionNameTouched ? "先给它取一个名字吧。" : "";
            bool valid = !busy && !string.IsNullOrEmpty(name) && name.Length <= 16;
            adoptionConfirmButton.interactable = valid;
            Image image = adoptionConfirmButton.GetComponent<Image>();
            if (image != null) image.color = valid ? Pine : Hex("93ADA6");
            ColorBlock colors = adoptionConfirmButton.colors;
            colors.normalColor = Color.white;
            colors.highlightedColor = new Color(1f, 1f, 1f, 0.92f);
            colors.pressedColor = new Color(1f, 1f, 1f, 0.84f);
            colors.disabledColor = Color.white;
            colors.colorMultiplier = 1f;
            adoptionConfirmButton.colors = colors;
            Text label = adoptionConfirmButton.transform.Find("Label")?.GetComponent<Text>();
            if (label != null) label.text = busy ? "正在领养…" : "确认领养";
            if (adoptionValidationText != null) adoptionValidationText.text = validation;
        }

        private void ShowAdoptionSubmittingPreview()
        {
            busy = true;
            UpdateAdoptionControls();
        }

        private void ShowHome()
        {
            ClearScreen();
            adoptionPreview = false;
            SetAdoptionPresentation(false, selectedSpecies);
            SetModel(pet?.species ?? selectedSpecies);
            ApplyHomeAnimation();
            int day = progress == null ? 1 : progress.currentDay;
            ShowHomeHeader(day);
            Label(screen, "●  " + HomeStatusLine(), 27, Pine, TextAnchor.MiddleCenter,
                new Vector2(.10f, .742f), new Vector2(.90f, .785f), FontStyle.Bold);

            bool hasPending = state?.pendingDecision != null && !string.IsNullOrWhiteSpace(state.pendingDecision.content);
            RectTransform card = Panel(screen, "HomeStoryCard",
                new Vector2(.055f, hasPending ? .190f : .220f), new Vector2(.945f, hasPending ? .500f : .415f), Paper, UiDesignTokens.RadiusXlarge);
            string title = state?.displayState?.title;
            if (string.IsNullOrWhiteSpace(title)) title = hasPending ? "它想听听你的建议" : StatusText(state?.status);
            Label(card, title, 39, Ink, TextAnchor.MiddleLeft,
                new Vector2(0.065f, hasPending ? 0.80f : 0.68f), new Vector2(0.935f, 0.94f), FontStyle.Bold);

            string narrative = state?.displayState?.description;
            if (string.IsNullOrWhiteSpace(narrative)) narrative = "它正在把今天的小事慢慢收进自己的日子里。";
            Label(card, narrative, hasPending ? 26 : 28, Ink, TextAnchor.UpperLeft,
                new Vector2(0.065f, hasPending ? 0.60f : 0.36f), new Vector2(0.935f, hasPending ? 0.78f : 0.62f), FontStyle.Normal);
            Label(card, EnergyMoodText(), 23, new Color(Pine.r, Pine.g, Pine.b, 0.88f), TextAnchor.MiddleLeft,
                new Vector2(0.065f, hasPending ? 0.50f : 0.18f), new Vector2(0.935f, hasPending ? 0.58f : 0.29f), FontStyle.Normal);
            if (hasPending)
            {
                Label(card, "“" + state.pendingDecision.content + "”", 24, Pine, TextAnchor.UpperLeft,
                    new Vector2(.065f, .37f), new Vector2(.935f, .49f), FontStyle.Bold);
                QuickReplyView[] replies = state.pendingDecision.quickReplies ?? Array.Empty<QuickReplyView>();
                for (int index = 0; index < replies.Length && index < 4; index++)
                {
                    QuickReplyView reply = replies[index];
                    int row = index / 2;
                    int column = index % 2;
                    float left = column == 0 ? 0.065f : 0.515f;
                    Color color = index == 0 ? Pine : Fog;
                    Color textColor = index == 0 ? Color.white : Ink;
                    float bottom = row == 0 ? .185f : .005f;
                    Button(card, reply.text, new Vector2(left, bottom), new Vector2(left + .42f, bottom + .165f), color,
                        () => StartCoroutine(SendHomeChatRoutine(reply.text)), 19, textColor);
                }
            }

            string bubble = busy ? "正在想……" : LatestHomeBubble();
            if (!string.IsNullOrWhiteSpace(bubble))
            {
                bool dog = pet?.species == "DOG";
                Vector2 bubbleMin = dog ? new Vector2(0.64f, 0.635f) : new Vector2(0.03f, 0.635f);
                Vector2 bubbleMax = dog ? new Vector2(0.97f, 0.755f) : new Vector2(0.36f, 0.755f);
                RectTransform petBubble = Panel(screen, "PetReplyBubble", bubbleMin, bubbleMax, Paper, UiDesignTokens.RadiusLarge);
                Label(petBubble, bubble, 28, Ink, TextAnchor.UpperLeft, new Vector2(.08f,.28f), new Vector2(.92f,.92f), FontStyle.Normal);
                Label(petBubble, dog ? "◀" : "▶", 22, Pine, TextAnchor.MiddleCenter, dog ? new Vector2(.02f,.30f) : new Vector2(.90f,.30f), dog ? new Vector2(.11f,.58f) : new Vector2(.99f,.58f), FontStyle.Bold);
                Button(petBubble, "查看完整对话", new Vector2(.08f,.04f), new Vector2(.92f,.25f), Color.clear, ShowChatPage, 21, Pine);
            }
            InputField homeInput = Input(screen, "和" + (pet?.name ?? "它") + "说点什么……", new Vector2(0.055f, 0.105f), new Vector2(0.715f, 0.175f));
            homeInput.characterLimit = 100;
            Button homeSend = Button(screen, "发送", new Vector2(0.735f, 0.105f), new Vector2(0.945f, 0.175f), Pine,
                () => SendHomeChat(homeInput), 21);
            EnableKeyboardAvoidance(homeInput, homeSend);
            SetButtonEnabled(homeSend, !busy, "发送", "发送中");
            Button(screen, "◌  聊天记录", new Vector2(.055f, .180f), new Vector2(.36f, .235f), Color.clear, ShowChatPage, 21, Pine);
            RectTransform navigation = CreateRect("HomeNavigation", screen, new Vector2(0.055f, 0.018f), new Vector2(0.945f, 0.078f));
            Button(navigation, "●  今天", new Vector2(0f, 0f), new Vector2(0.47f, 1f), Pine, () => StartCoroutine(OpenEvent()), 20);
            Button(navigation, "▤  共同日记", new Vector2(0.53f, 0f), new Vector2(1f, 1f), Fog, ShowDiaryList, 20, Ink);
        }

        private void ShowHomeHeader(int day)
        {
            RectTransform header = CreateRect("HomeHeader", screen, new Vector2(0.06f, 0.805f), new Vector2(0.94f, 0.955f));
            Label(header, "VIRTUAL AI PET", 17, Coral, TextAnchor.MiddleLeft,
                new Vector2(0f, 0.69f), new Vector2(0.65f, 0.93f), FontStyle.Bold);
            Label(header, pet?.name ?? "它", 43, Ink, TextAnchor.MiddleLeft,
                new Vector2(0f, 0.28f), new Vector2(0.75f, 0.75f), FontStyle.Bold);
            Label(header, "和你生活的第 " + day + " 天", 21, new Color(Pine.r, Pine.g, Pine.b, 0.82f), TextAnchor.MiddleLeft,
                new Vector2(0f, 0.04f), new Vector2(0.80f, 0.31f), FontStyle.Normal);
        }

        private string HomeStatusLine()
        {
            if (state?.status == "OUTING" || state?.status == "EXPLORING") return "正在" + LocationText(state?.location) + "附近探索";
            if (state?.status == "PREPARING_OUTING") return "正在考虑要不要外出";
            if (state?.status == "HOME_IDLE_AFTER_EVENT") return "已经回到湖边小屋";
            if (state?.status == "RESTING") return "在湖边小屋休息";
            return LocationText(state?.location) + " · " + NaturalActionText(state?.action);
        }

        private string EnergyMoodText()
        {
            string energy = (state?.energy ?? 100) >= 65 ? "精力充足" : "精力有些疲惫";
            string mood = (state?.mood ?? 50) >= 65 ? "心情很好" : "心情平静";
            return energy + " · " + mood;
        }

        private string LatestHomeBubble()
        {
            if (latestReply != null && !string.IsNullOrWhiteSpace(latestReply.reply)) return latestReply.reply;
            if (state?.proactiveMessage != null && !string.IsNullOrWhiteSpace(state.proactiveMessage.content)) return state.proactiveMessage.content;
            return null;
        }

        private void SendHomeChat(InputField input)
        {
            if (busy || string.IsNullOrWhiteSpace(input?.text)) return;
            string message = input.text.Trim();
            input.text = string.Empty;
            StartCoroutine(SendHomeChatRoutine(message));
        }

        private IEnumerator SendHomeChatRoutine(string message)
        {
            busy = true;
            ShowHome();
            PetReplyView result = null; string error = null;
            yield return api.Post<PetReplyRequest, PetReplyView>("/pets/" + petNo + "/replies",
                new PetReplyRequest { message = message, requestId = Guid.NewGuid().ToString("N") }, value => result = value, value => error = value);
            busy = false;
            if (result == null) { Toast("没能送出去，再试一次吧"); ShowHome(); yield break; }
            latestReply = result;
            yield return api.Get<ChatHistoryView>("/pets/" + petNo + "/chat/history", value => chatHistory = value, value => error = value);
            yield return api.Get<StateView>("/pets/" + petNo + "/state", value => state = value, value => error = value);
            ShowHome();
        }

        private IEnumerator OpenEvent()
        {
            ShowLoading("正在翻开今天的故事…");
            currentEvent = null;
            string errorMessage = null;
            yield return api.Get<EventView>("/pets/" + petNo + "/events/today",
                value => currentEvent = value, error => errorMessage = error);
            if (currentEvent == null)
            {
                ShowNetworkError(errorMessage, ShowHome);
                yield break;
            }
            if (currentEvent.status == "COMPLETED") ShowCompletedEvent();
            else ShowEvent();
        }

        private void ShowEvent()
        {
            ClearScreen();
            SetAdoptionPresentation(false, pet.species);
            SetModel(pet.species);
            Header("今天的事", "第 " + currentEvent.dayIndex + " 天 · " + currentEvent.title);

            RectTransform card = Panel(screen, "EventCard", new Vector2(.055f, .025f), new Vector2(.945f, .47f), Paper, UiDesignTokens.RadiusXlarge);
            Label(card, "它想听听你的建议", 24, Coral, TextAnchor.MiddleLeft,
                new Vector2(.07f, .86f), new Vector2(.93f, .96f), FontStyle.Bold);
            Label(card, currentEvent.description, 28, Ink, TextAnchor.UpperLeft,
                new Vector2(.07f, .67f), new Vector2(.93f, .85f), FontStyle.Normal);
            Label(card, "选择一句最想对它说的话", 22, new Color(Pine.r, Pine.g, Pine.b, .90f), TextAnchor.MiddleLeft,
                new Vector2(.07f, .59f), new Vector2(.93f, .67f), FontStyle.Normal);

            EventOption[] options = currentEvent.options ?? Array.Empty<EventOption>();
            for (int index = 0; index < options.Length && index < 3; index++)
            {
                EventOption option = options[index];
                float top = .55f - index * .175f;
                bool primary = index == 0;
                Button(card, (primary ? "推荐  " : string.Empty) + option.text,
                    new Vector2(.07f, top - .145f), new Vector2(.93f, top), primary ? Pine : Fog,
                    () => SubmitChoice(option.optionId), 23, primary ? Color.white : Ink);
            }
            Button(card, "稍后再看", new Vector2(.30f, .005f), new Vector2(.70f, .060f), Color.clear, ShowHome, 20, Pine);
        }

        private void SubmitChoice(string optionId)
        {
            if (!busy) StartCoroutine(SubmitChoiceRoutine(optionId));
        }

        private IEnumerator SubmitChoiceRoutine(string optionId)
        {
            busy = true;
            ShowLoading("它正在认真考虑你的建议…");
            ChoiceResult result = null;
            string errorMessage = null;
            yield return api.Post<ChoiceRequest, ChoiceResult>(
                "/pets/" + petNo + "/events/" + currentEvent.recordId + "/choice",
                new ChoiceRequest { optionId = optionId }, value => result = value, error => errorMessage = error);
            busy = false;
            if (result == null)
            {
                ShowNetworkError(errorMessage, ShowEvent);
                yield break;
            }
            currentEvent = result.@event;
            state = result.state;
            ShowCompletedEvent();
        }

        private void ShowCompletedEvent()
        {
            ClearScreen();
            SetAdoptionPresentation(false, pet.species);
            SetModel(pet.species);
            Header("今天的事", "它做出了自己的决定");

            RectTransform card = Panel(screen, "ResultCard", new Vector2(.055f, .045f), new Vector2(.945f, .44f), Paper, UiDesignTokens.RadiusXlarge);
            Label(card, "它的选择", 23, Coral, TextAnchor.MiddleLeft, new Vector2(.07f, .84f), new Vector2(.93f, .95f), FontStyle.Bold);
            Label(card, currentEvent.petDecision ?? "故事仍在继续", 34, Ink, TextAnchor.MiddleLeft,
                new Vector2(.07f, .65f), new Vector2(.93f, .83f), FontStyle.Bold);
            Label(card, currentEvent.resultText ?? "它把今天的经历好好收进了记忆里。", 26, Ink,
                TextAnchor.UpperLeft, new Vector2(.07f, .37f), new Vector2(.93f, .64f), FontStyle.Normal);
            Label(card, "你的建议影响了过程，但最后的选择属于它自己。", 20, new Color(Pine.r, Pine.g, Pine.b, .90f),
                TextAnchor.MiddleLeft, new Vector2(.07f, .27f), new Vector2(.93f, .36f), FontStyle.Italic);
            Button(card, "回到小屋", new Vector2(.07f, .075f), new Vector2(.93f, .225f), Pine, () => StartCoroutine(LoadHome()), 23);
            Button(card, "阅读共同日记", new Vector2(.29f, .005f), new Vector2(.71f, .065f), Color.clear, ShowDiaryList, 20, Pine);
        }

        private void ShowDiaryList()
        {
            ClearScreen();
            HideModel();
            SetReadingPresentation();
            Header("共同日记", latestDiary == null ? "今晚九点后，今天会写进这里" : "把我们各自经历的事，收在同一页里");
            RectTransform paper = Panel(screen, "DiaryList", new Vector2(.06f, .115f), new Vector2(.94f, .785f), Paper, UiDesignTokens.RadiusXlarge);
            if (diaryItems == null || diaryItems.Length == 0)
            {
                Label(paper, "今天还没有可查看的日记", 38, Ink, TextAnchor.MiddleCenter,
                    new Vector2(0.08f, 0.52f), new Vector2(0.92f, 0.70f), FontStyle.Bold);
                Label(paper, "今晚九点后，它会把已经发生的事写下来。", 27, new Color(Pine.r, Pine.g, Pine.b, .88f), TextAnchor.MiddleCenter,
                    new Vector2(0.08f, 0.35f), new Vector2(0.92f, 0.50f), FontStyle.Normal);
            }
            else
            {
                for (int index = 0; index < diaryItems.Length && index < 4; index++)
                {
                    DiarySummaryView item = diaryItems[index];
                    float top = .93f - index * .22f;
                    RectTransform card = Panel(paper, "DiaryCard", new Vector2(.07f, top - .20f), new Vector2(.93f, top),
                        index == 0 ? new Color(Mint.r, Mint.g, Mint.b, .62f) : Fog, UiDesignTokens.RadiusLarge);
                    Button(card, "阅读", new Vector2(.73f, .10f), new Vector2(.93f, .60f), Color.clear,
                        () => StartCoroutine(LoadDiaryDetail(item.diaryDate)), 20, Pine);
                    Label(card, item.diaryDate, 19, Coral, TextAnchor.MiddleLeft, new Vector2(.06f, .73f), new Vector2(.68f, .93f), FontStyle.Bold);
                    Label(card, item.title, 28, Ink, TextAnchor.MiddleLeft, new Vector2(.06f, .43f), new Vector2(.90f, .75f), FontStyle.Bold);
                    Label(card, item.preview, 21, new Color(Pine.r, Pine.g, Pine.b, .92f), TextAnchor.UpperLeft,
                        new Vector2(.06f, .10f), new Vector2(.69f, .43f), FontStyle.Normal);
                }
            }
            Button(screen, "回到小屋", new Vector2(.18f, .035f), new Vector2(.82f, .105f), Pine, ShowHome, 26);
        }

        private IEnumerator LoadDiaryDetail(string diaryDate)
        {
            ShowLoading("正在翻开这一天…");
            DiaryDetailView detail = null;
            string errorMessage = null;
            yield return api.Get<DiaryDetailView>("/pets/" + petNo + "/diaries/" + diaryDate,
                value => detail = value, error => errorMessage = error);
            if (detail == null)
            {
                ShowNetworkError(errorMessage, ShowDiaryList);
                yield break;
            }
            currentDiary = detail;
            ShowDiaryDetail();
        }

        private void ShowDiaryDetail()
        {
            ClearScreen();
            HideModel();
            SetReadingPresentation();
            Header("共同日记", "把这一天轻轻收好");
            RectTransform paper = Panel(screen, "DiaryDetail", new Vector2(.06f, .115f), new Vector2(.94f, .80f), Paper, UiDesignTokens.RadiusXlarge);
            Label(paper, currentDiary?.diaryDate ?? "今天", 20, Coral, TextAnchor.MiddleLeft,
                new Vector2(0.09f, 0.86f), new Vector2(0.91f, 0.94f), FontStyle.Bold);
            Label(paper, currentDiary?.title ?? "空白的一页", 38, Ink, TextAnchor.MiddleLeft,
                new Vector2(0.09f, 0.72f), new Vector2(0.91f, 0.87f), FontStyle.Bold);
            ScrollableDiaryBody(paper, currentDiary?.content ?? "日记暂时没有内容。",
                new Vector2(0.09f, 0.21f), new Vector2(0.91f, 0.68f));
            Label(paper, "今日情绪 · " + EmotionText(currentDiary?.emotion), 21, new Color(Pine.r, Pine.g, Pine.b, 0.90f), TextAnchor.MiddleLeft,
                new Vector2(0.09f, 0.10f), new Vector2(0.91f, 0.18f), FontStyle.Bold);
            Button(screen, "‹  日记列表", new Vector2(.08f, .035f), new Vector2(.44f, .105f), Color.clear, ShowDiaryList, 22, Pine);
        }

        private void ShowReply()
        {
            ClearScreen();
            SetModel(pet?.species ?? selectedSpecies);
            Header("陪它聊聊", aiStatus != null && aiStatus.enabled
                ? "它会用自己的语气回应你"
                : "当前使用安心模板回应，故事仍会完整保存");
            RectTransform card = Panel(screen, "ReplyCard", new Vector2(0.055f, 0.055f), new Vector2(0.945f, 0.42f), Paper, 34);
            Label(card, latestReply == null ? "今天想对它说什么？" : (pet?.name ?? "它") + "回应了你",
                32, Ink, TextAnchor.MiddleLeft, new Vector2(0.07f, 0.74f), new Vector2(0.93f, 0.92f), FontStyle.Bold);

            if (latestReply == null)
            {
                InputField message = Input(card, "比如：今天也辛苦啦，我会等你回家。",
                    new Vector2(0.07f, 0.43f), new Vector2(0.93f, 0.71f));
                message.characterLimit = 100;
                Button(card, "送出消息", new Vector2(0.07f, 0.17f), new Vector2(0.93f, 0.38f), Coral,
                    () => SubmitReply(message.text), 25);
                Button(card, "先回首页", new Vector2(0.30f, 0.01f), new Vector2(0.70f, 0.07f),
                    Color.clear, ShowHome, 20, Pine);
            }
            else
            {
                Label(card, latestReply.reply, 29, Ink, TextAnchor.UpperLeft,
                    new Vector2(0.07f, 0.38f), new Vector2(0.93f, 0.72f), FontStyle.Normal);
                string source = latestReply.generationStatus == "SUCCESS" ? "AI 表达" : "模板回应";
                Label(card, source + "  ·  今天还可回应 " + latestReply.remainingReplies + " 次", 21,
                    Pine, TextAnchor.MiddleLeft, new Vector2(0.07f, 0.25f), new Vector2(0.93f, 0.37f), FontStyle.Bold);
                Button(card, "再说一句", new Vector2(0.07f, 0.09f), new Vector2(0.48f, 0.22f), Coral,
                    () => { latestReply = null; ShowReply(); }, 22);
                Button(card, "回到小屋", new Vector2(0.52f, 0.09f), new Vector2(0.93f, 0.22f), Pine, ShowHome, 22);
            }
        }

        private void ShowChatPage()
        {
            StartCoroutine(LoadChatPage());
        }

        private IEnumerator LoadChatPage()
        {
            chatPageActive = true;
            ClearScreen();
            HideModel();
            Label(screen, "正在打开你们的对话…", 25, Pine, TextAnchor.MiddleCenter, new Vector2(0.1f, 0.45f), new Vector2(0.9f, 0.55f), FontStyle.Bold);
            string error = null;
            yield return api.Get<ChatHistoryView>("/pets/" + petNo + "/chat/history", value => chatHistory = value, value => error = value);
            if (!string.IsNullOrEmpty(error)) { ShowNetworkError(error, ShowHome); yield break; }
            RenderChatPage();
        }

        private void RenderChatPage()
        {
            ClearScreen();
            HideModel();
            SetReadingPresentation();
            RectTransform topBar = CreateRect("ChatTopBar", screen, new Vector2(.05f, .825f), new Vector2(.95f, .955f));
            Button(topBar, "‹", new Vector2(0f, .20f), new Vector2(.13f, .80f), Fog, () => StartCoroutine(LoadHome()), 30, Ink);
            Label(topBar, pet?.name ?? "它", 34, Ink, TextAnchor.MiddleLeft, new Vector2(.17f, .48f), new Vector2(.77f, .92f), FontStyle.Bold);
            Label(topBar, HomeStatusLine(), 20, new Color(Pine.r, Pine.g, Pine.b, .82f), TextAnchor.MiddleLeft, new Vector2(.17f, .12f), new Vector2(.88f, .50f), FontStyle.Normal);
            Label(topBar, "对话记录", 17, Coral, TextAnchor.MiddleRight, new Vector2(.70f, .56f), new Vector2(1f, .86f), FontStyle.Bold);

            RectTransform list = CreateScrollViewport(screen, "ChatHistory", new Vector2(.045f, .245f), new Vector2(.955f, .805f));
            ChatMessageView[] messages = chatHistory?.messages ?? Array.Empty<ChatMessageView>();
            int start = Mathf.Max(0, messages.Length - 30);
            if (messages.Length == 0)
            {
                Label(list, "和它说句话吧。\n它会记得你们一起经历的事。", 24, Pine, TextAnchor.MiddleCenter, new Vector2(.1f,.4f), new Vector2(.9f,.6f), FontStyle.Normal);
            }
            else
            {
                RectTransform content = CreateChatScrollContent(list, messages, start);
                ScrollRect scroll = list.GetComponent<ScrollRect>();
                scroll.content = content;
                Canvas.ForceUpdateCanvases();
                scroll.verticalNormalizedPosition = 0f;
            }
            if (busy) Label(screen, (pet?.name ?? "它") + "正在想……", 20, Pine, TextAnchor.MiddleLeft, new Vector2(.07f,.215f), new Vector2(.55f,.245f), FontStyle.Italic);
            chatComposer = Input(screen, "和它说点什么……", new Vector2(.05f,.125f), new Vector2(.72f,.195f)); chatComposer.characterLimit = 100;
            Button send = Button(screen, busy ? "发送中" : "发送", new Vector2(.75f,.125f), new Vector2(.95f,.195f), Pine, () => SendFromChat(chatComposer.text), 20);
            EnableKeyboardAvoidance(chatComposer, send);
            SetButtonEnabled(send, !busy, "发送", "发送中");
            if (state?.pendingDecision?.quickReplies != null)
                for (int i=0;i<state.pendingDecision.quickReplies.Length && i<2;i++) { QuickReplyView q=state.pendingDecision.quickReplies[i]; Button(screen,q.text,new Vector2(.05f+i*.46f,.200f),new Vector2(.49f+i*.46f,.245f),i==0?Pine:Fog,()=>SendFromChat(q.text),17,i==0?Color.white:Ink); }
            if (!string.IsNullOrEmpty(failedChatMessage)) Button(screen, "发送失败，点击重试", new Vector2(.05f,.250f), new Vector2(.45f,.300f), Coral, () => SendFromChat(failedChatMessage), 17);
        }

        private RectTransform CreateScrollViewport(Transform parent, string name, Vector2 min, Vector2 max)
        {
            RectTransform viewport = Panel(parent, name, min, max, new Color(Paper.r, Paper.g, Paper.b, .82f), UiDesignTokens.RadiusLarge);
            Mask mask = viewport.gameObject.AddComponent<Mask>();
            mask.showMaskGraphic = true;
            ScrollRect scroll = viewport.gameObject.AddComponent<ScrollRect>();
            scroll.viewport = viewport;
            scroll.horizontal = false;
            scroll.vertical = true;
            scroll.movementType = ScrollRect.MovementType.Clamped;
            scroll.scrollSensitivity = 32f;
            return viewport;
        }

        private RectTransform CreateChatScrollContent(RectTransform viewport, ChatMessageView[] messages, int start)
        {
            float cursor = 28f;
            int messageCount = messages.Length - start;
            float[] heights = new float[messageCount];
            for (int index = 0; index < messageCount; index++)
            {
                ChatMessageView item = messages[start + index];
                string value = item.content ?? string.Empty;
                heights[index] = Mathf.Clamp(84f + Mathf.Ceil(value.Length / 16f) * 30f, 96f, 230f);
                if (IsStoryMessage(item)) heights[index] += 28f;
                cursor += heights[index] + 18f;
            }

            RectTransform content = CreateRect("ChatHistoryContent", viewport, Vector2.zero, Vector2.one);
            content.anchorMin = new Vector2(0f, 1f);
            content.anchorMax = new Vector2(1f, 1f);
            content.pivot = new Vector2(.5f, 1f);
            content.sizeDelta = new Vector2(0f, Mathf.Max(viewport.rect.height, cursor));
            float y = -28f;
            for (int index = 0; index < messageCount; index++)
            {
                ChatMessageView item = messages[start + index];
                bool user = item.role == "USER";
                bool story = IsStoryMessage(item);
                float width = story ? .88f : (user ? .62f : .70f);
                float x = story ? .06f : (user ? .94f - width : .06f);
                Color background = story ? UiDesignTokens.SystemMessageBackground : (user ? Pine : Fog);
                RectTransform bubble = FixedPanel(content, story ? "ActiveStoryMessage" : "ChatMessageBubble", new Vector2(x, y), new Vector2(width, heights[index]), background, UiDesignTokens.RadiusLarge);
                if (story)
                {
                    Label(bubble, "它想告诉你", 16, Coral, TextAnchor.MiddleLeft, new Vector2(.08f,.70f), new Vector2(.92f,.92f), FontStyle.Bold);
                    Label(bubble, item.content, 22, Ink, TextAnchor.UpperLeft, new Vector2(.08f,.12f), new Vector2(.92f,.70f), FontStyle.Normal);
                }
                else
                {
                    Label(bubble, item.content, 22, user ? Color.white : Ink, TextAnchor.UpperLeft, new Vector2(.08f,.12f), new Vector2(.92f,.88f), FontStyle.Normal);
                }
                y -= heights[index] + 18f;
            }
            return content;
        }

        private static bool IsStoryMessage(ChatMessageView item)
        {
            if (item == null || item.role == "USER") return false;
            return string.Equals(item.messageType, "PROACTIVE", StringComparison.OrdinalIgnoreCase)
                || string.Equals(item.messageType, "EVENT_PROPOSAL", StringComparison.OrdinalIgnoreCase)
                || string.Equals(item.messageType, "EVENT_RETURN", StringComparison.OrdinalIgnoreCase);
        }

        private RectTransform FixedPanel(Transform parent, string name, Vector2 anchorPosition, Vector2 normalizedSize, Color color, float radius)
        {
            RectTransform panel = Panel(parent, name, Vector2.up, Vector2.up, color, radius);
            panel.pivot = new Vector2(0f, 1f);
            panel.anchorMin = new Vector2(anchorPosition.x, 1f);
            panel.anchorMax = new Vector2(anchorPosition.x + normalizedSize.x, 1f);
            panel.anchoredPosition = new Vector2(0f, anchorPosition.y);
            panel.sizeDelta = new Vector2(0f, normalizedSize.y);
            return panel;
        }

        private static void EnableKeyboardAvoidance(InputField input, Button send)
        {
            if (input != null && input.GetComponent<KeyboardAvoidance>() == null) input.gameObject.AddComponent<KeyboardAvoidance>();
            if (send != null && send.GetComponent<KeyboardAvoidance>() == null) send.gameObject.AddComponent<KeyboardAvoidance>();
        }

        private void SendFromChat(string text)
        {
            if (busy || string.IsNullOrWhiteSpace(text)) return;
            StartCoroutine(SendChatRoutine(text.Trim()));
        }

        private IEnumerator SendChatRoutine(string text)
        {
            busy = true; failedChatMessage = null; RenderChatPage();
            PetReplyView result = null; string error = null;
            yield return api.Post<PetReplyRequest, PetReplyView>("/pets/" + petNo + "/replies", new PetReplyRequest { message=text, requestId=Guid.NewGuid().ToString("N") }, value=>result=value, value=>error=value);
            busy = false;
            if (result == null) { failedChatMessage=text; RenderChatPage(); yield break; }
            yield return api.Get<ChatHistoryView>("/pets/" + petNo + "/chat/history", value=>chatHistory=value, value=>error=value);
            latestReply=result; RenderChatPage();
        }

        private void SubmitReply(string message)
        {
            if (busy) return;
            if (string.IsNullOrWhiteSpace(message))
            {
                Toast("写一句话再送给它吧");
                return;
            }
            StartCoroutine(SubmitReplyRoutine(message.Trim()));
        }

        private IEnumerator SubmitReplyRoutine(string message)
        {
            busy = true;
            ShowLoading("它正在认真听你说…");
            PetReplyView result = null;
            string errorMessage = null;
            yield return api.Post<PetReplyRequest, PetReplyView>("/pets/" + petNo + "/replies",
                new PetReplyRequest { message = message, requestId = Guid.NewGuid().ToString("N") },
                value => result = value, error => errorMessage = error);
            busy = false;
            if (result == null)
            {
                ShowNetworkError(errorMessage, ShowReply);
                yield break;
            }
            latestReply = result;
            yield return api.Get<StateView>("/pets/" + petNo + "/state", value => state = value,
                error => errorMessage = error);
            yield return api.Get<ChatHistoryView>("/pets/" + petNo + "/chat/history", value => chatHistory = value,
                error => errorMessage = error);
            if (!string.IsNullOrEmpty(errorMessage)) SetConnection(false, errorMessage);
            ShowHome();
        }

        private void ShowLoading(string message)
        {
            ClearScreen();
            HideModel();
            SetReadingPresentation();
            Label(screen, "VIRTUAL AI PET", 17, Coral, TextAnchor.MiddleCenter,
                new Vector2(0.1f, 0.59f), new Vector2(0.9f, 0.63f), FontStyle.Bold);
            Label(screen, message, 29, Ink, TextAnchor.MiddleCenter,
                new Vector2(0.1f, 0.48f), new Vector2(0.9f, 0.58f), FontStyle.Bold);
            Label(screen, "这不会太久。", 18, new Color(Pine.r, Pine.g, Pine.b, 0.78f), TextAnchor.MiddleCenter,
                new Vector2(0.1f, 0.42f), new Vector2(0.9f, 0.47f), FontStyle.Normal);
        }

        private void ShowNetworkError(string error, Action retry)
        {
            ClearScreen();
            HideModel();
            SetReadingPresentation();
            SetConnection(false, "连接中断");
            RectTransform card = Panel(screen, "ErrorCard", new Vector2(0.09f, 0.31f), new Vector2(0.91f, 0.66f), Paper, 34);
            Label(card, "暂时没能连上小屋", 32, Ink, TextAnchor.MiddleCenter,
                new Vector2(0.08f, 0.67f), new Vector2(0.92f, 0.90f), FontStyle.Bold);
            Label(card, "请检查网络后再试一次。", 21, new Color(Pine.r, Pine.g, Pine.b, 0.84f), TextAnchor.MiddleCenter,
                new Vector2(0.08f, 0.39f), new Vector2(0.92f, 0.66f), FontStyle.Normal);
            Button(card, "再试一次", new Vector2(0.14f, 0.13f), new Vector2(0.86f, 0.34f), Coral,
                () => retry?.Invoke(), 25);
        }

        private void BuildCanvas()
        {
            font = Font.CreateDynamicFontFromOSFont(new[] { "PingFang SC", "Hiragino Sans GB", "Arial" }, 32);
            GameObject canvasObject = new GameObject("AppCanvas", typeof(Canvas), typeof(CanvasScaler), typeof(GraphicRaycaster));
            canvas = canvasObject.GetComponent<Canvas>();
            canvas.renderMode = RenderMode.ScreenSpaceOverlay;
            CanvasScaler scaler = canvasObject.GetComponent<CanvasScaler>();
            scaler.uiScaleMode = CanvasScaler.ScaleMode.ScaleWithScreenSize;
            scaler.referenceResolution = new Vector2(1080, 1920);
            scaler.matchWidthOrHeight = 0.5f;

            Image background = canvasObject.AddComponent<Image>();
            background.color = new Color(Cream.r, Cream.g, Cream.b, 0.18f);
            RectTransform safeArea = CreateRect("SafeArea", canvas.transform, Vector2.zero, Vector2.one);
            safeArea.gameObject.AddComponent<SafeAreaContainer>();
            screen = CreateRect("Screen", safeArea, Vector2.zero, Vector2.one);

            if (FindAnyObjectByType<EventSystem>() == null)
            {
                new GameObject("EventSystem", typeof(EventSystem), typeof(StandaloneInputModule));
            }
            RectTransform badge = Panel(safeArea, "ConnectionBadge",
                new Vector2(0.72f, 0.958f), new Vector2(0.955f, 0.986f), new Color(Paper.r, Paper.g, Paper.b, 0.62f), 10);
            connectionText = Label(badge, "正在连接", 15, new Color(Pine.r, Pine.g, Pine.b, 0.82f), TextAnchor.MiddleCenter, Vector2.zero, Vector2.one, FontStyle.Bold);
        }

        private void ShowAdoptionHeader()
        {
            RectTransform header = CreateRect("AdoptionHeader", screen, new Vector2(0.07f, 0.775f), new Vector2(0.93f, 0.945f));
            Label(header, "VIRTUAL AI PET", 18, Coral, TextAnchor.MiddleLeft,
                new Vector2(0f, 0.71f), new Vector2(0.68f, 0.93f), FontStyle.Bold);
            Label(header, "领养一位新家人", 46, Ink, TextAnchor.MiddleLeft,
                new Vector2(0f, 0.34f), new Vector2(1f, 0.73f), FontStyle.Bold);
            Label(header, "它会在你离开后，继续拥有自己的小日子", 23, new Color(Pine.r, Pine.g, Pine.b, 0.82f), TextAnchor.MiddleLeft,
                new Vector2(0f, 0.05f), new Vector2(1f, 0.34f), FontStyle.Normal);
        }

        private void Header(string title, string subtitle)
        {
            RectTransform header = Panel(screen, "Header", new Vector2(0f, 0.79f), new Vector2(1f, 1f),
                new Color(Paper.r, Paper.g, Paper.b, 0.94f), 0);
            Label(header, "VIRTUAL AI PET", 19, Coral, TextAnchor.MiddleLeft,
                new Vector2(0.07f, 0.61f), new Vector2(0.62f, 0.77f), FontStyle.Bold);
            Label(header, title, 45, Ink, TextAnchor.MiddleLeft,
                new Vector2(0.07f, 0.30f), new Vector2(0.93f, 0.61f), FontStyle.Bold);
            Label(header, subtitle, 23, Pine, TextAnchor.MiddleLeft,
                new Vector2(0.07f, 0.10f), new Vector2(0.93f, 0.30f), FontStyle.Normal);
        }

        private void SetModel(string species)
        {
            HideModel();
            GameObject prefab = species == "DOG" ? dogPrefab : catPrefab;
            if (prefab == null) return;
            activePet = Instantiate(prefab, new Vector3(0f, 0f, 0f), Quaternion.identity);
            activePet.name = species == "DOG" ? "DogPreview" : "CatPreview";
            NormalizeModel(activePet, species);
            Animator animator = activePet.GetComponentInChildren<Animator>();
            if (animator == null) animator = activePet.AddComponent<Animator>();
            animator.runtimeAnimatorController = species == "DOG" ? dogAnimatorController : catAnimatorController;
            animator.applyRootMotion = false;
            petAnimation = activePet.AddComponent<PetAnimationController>();
            petAnimation.Bind(animator);
        }

        private void NormalizeModel(GameObject model, string species)
        {
            Renderer[] renderers = model.GetComponentsInChildren<Renderer>();
            if (renderers.Length == 0) return;
            Bounds bounds = renderers[0].bounds;
            for (int index = 1; index < renderers.Length; index++) bounds.Encapsulate(renderers[index].bounds);
            float largest = Mathf.Max(bounds.size.x, bounds.size.y, bounds.size.z);
            float targetSize = adoptionPreview ? AdoptionModelSize(species) : HomeModelSize(species);
            float scale = largest > 0.001f ? targetSize / largest : 1f;
            model.transform.localScale *= scale;
            bounds = renderers[0].bounds;
            for (int index = 1; index < renderers.Length; index++) bounds.Encapsulate(renderers[index].bounds);
            Vector3 presentationOffset = adoptionPreview ? AdoptionModelOffset(species) : HomeModelOffset(species);
            model.transform.position = new Vector3(-bounds.center.x, -bounds.min.y, -bounds.center.z) + presentationOffset;
        }

        private void HideModel()
        {
            if (activePet != null)
            {
                activePet.SetActive(false);
                Destroy(activePet);
            }
            activePet = null;
            petAnimation = null;
        }

        private void ApplyHomeAnimation()
        {
            if (petAnimation == null) return;
            if (state?.action == "EATING" || state?.action == "EAT")
            {
                petAnimation.PlayEating();
                return;
            }
            if (state?.status == "OUTING")
            {
                petAnimation.PlayWalk();
                return;
            }
            if (state?.status == "HOME_IDLE_AFTER_EVENT")
            {
                petAnimation.PlayCelebrate();
                return;
            }
            petAnimation.PlayIdle();
        }

        private static Vector3 HomeModelOffset(string species)
        {
            // The home card occupies the lower portrait viewport. This is a one-time
            // presentation framing offset, never an accumulated display animation.
            return species == "DOG" ? new Vector3(0f, 1.30f, 0f) : new Vector3(0f, 1.34f, 0f);
        }

        private static float HomeModelSize(string species)
        {
            // Keep both species above the taller pending-decision card on narrow portrait screens.
            return species == "DOG" ? 0.90f : 0.96f;
        }

        private void SetAdoptionPresentation(bool enabled, string species)
        {
            if (presentationCamera == null) presentationCamera = Camera.main;
            if (worldEnvironment == null)
            {
                GameObject world = GameObject.Find("WorldEnvironment");
                if (world != null) worldEnvironment = world;
            }
            if (worldEnvironment != null)
            {
                worldEnvironment.SetActive(!enabled);
                if (!enabled) SetHomeBackdropVisibility();
            }
            if (presentationCamera == null) return;
            presentationCamera.fieldOfView = enabled ? AdoptionCameraFieldOfView(species) : 34f;
            presentationCamera.backgroundColor = enabled ? Hex("F2EADB") : Hex("D8E7DF");
            presentationCamera.transform.position = enabled ? AdoptionCameraPosition(species) : new Vector3(0f, 1.35f, 5.8f);
            presentationCamera.transform.LookAt(enabled ? AdoptionCameraTarget(species) : new Vector3(0f, 1.35f, 0f));
        }

        // Reading-first screens use a quiet camera and no world objects so text never competes with 3D scenery.
        private void SetReadingPresentation()
        {
            if (presentationCamera == null) presentationCamera = Camera.main;
            if (worldEnvironment == null)
            {
                GameObject world = GameObject.Find("WorldEnvironment");
                if (world != null) worldEnvironment = world;
            }
            if (worldEnvironment != null) worldEnvironment.SetActive(false);
            if (presentationCamera == null) return;
            presentationCamera.backgroundColor = Cream;
            presentationCamera.transform.position = new Vector3(0f, 1.35f, 5.8f);
            presentationCamera.transform.LookAt(new Vector3(0f, 1.35f, 0f));
        }

        private void SetHomeBackdropVisibility()
        {
            if (worldEnvironment == null) return;
            foreach (Transform item in worldEnvironment.GetComponentsInChildren<Transform>(true))
            {
                if (item.name.StartsWith("Tree ", StringComparison.Ordinal)) item.gameObject.SetActive(false);
            }
        }

        private static float AdoptionModelSize(string species) => species == "DOG" ? 1.72f : 1.88f;
        private static Vector3 AdoptionModelOffset(string species) => species == "DOG"
            ? new Vector3(0f, 0.18f, 0f) : new Vector3(0f, 0.12f, 0f);
        private static float AdoptionCameraFieldOfView(string species) => species == "DOG" ? 42f : 41f;
        private static Vector3 AdoptionCameraPosition(string species) => species == "DOG"
            ? new Vector3(0f, 1.25f, 5.8f) : new Vector3(0f, 1.22f, 5.8f);
        private static Vector3 AdoptionCameraTarget(string species) => species == "DOG"
            ? new Vector3(0f, 0.48f, 0f) : new Vector3(0f, 0.58f, 0f);

        private void ClearScreen()
        {
            for (int index = screen.childCount - 1; index >= 0; index--) Destroy(screen.GetChild(index).gameObject);
        }

        private void SetConnection(bool online, string message)
        {
            if (connectionText == null) return;
            connectionText.text = (online ? "●  " : "○  ") + message;
            connectionText.color = online ? Pine : Coral;
        }

        private static string LocationText(string code) => code switch
        {
            "MIST_FOREST" => "薄雾树林",
            "OLD_MARKET" => "旧集市",
            "WIND_CHIME_LAKE" => "风铃湖",
            _ => "湖边小屋"
        };

        private static string ActionText(string code) => code switch
        {
            "WALK" => "正在散步",
            "SLEEP" => "睡得正香",
            "SIT" => "安静坐着",
            "OBSERVE" => "认真观察",
            _ => "自在待机"
        };

        private static string NaturalActionText(string code) => code switch
        {
            "WALK" => "正在散步",
            "SLEEP" => "正在休息",
            "SIT" => "安静陪着你",
            "OBSERVE" => "认真观察",
            _ => "正在休息"
        };

        private static string StatusText(string code) => code switch
        {
            "EXPLORING" => "它正在外面探索",
            "OUTING" => "它正在树林附近探索",
            "PREPARING_OUTING" => "它站在门口等建议",
            "HOME_IDLE_AFTER_EVENT" => "它已经从树林回来了",
            "RESTING" => "它正在休息",
            _ => "它在小屋等着新的故事"
        };

        private string HomePetLine()
        {
            string name = pet?.name ?? "它";
            if (latestReply != null && !string.IsNullOrWhiteSpace(latestReply.reply))
                return name + "：" + latestReply.reply;
            if (state?.proactiveMessage != null && !string.IsNullOrWhiteSpace(state.proactiveMessage.content))
                return name + "：" + state.proactiveMessage.content;
            if (state?.status == "OUTING" || state?.status == "EXPLORING")
                return name + "：我已经到树林附近了，等我回去再慢慢告诉你。";
            if (chatHistory?.messages != null)
            {
                for (int index = chatHistory.messages.Length - 1; index >= 0; index--)
                {
                    ChatMessageView message = chatHistory.messages[index];
                    if (message.role == "PET" && !string.IsNullOrWhiteSpace(message.content))
                        return name + "：" + message.content;
                }
            }
            if (state?.status == "PREPARING_OUTING") return name + "：我想去树林附近看看。";
            if (state?.status == "RESTING") return name + "：我先睡一小会儿，你的话我醒来会看见。";
            return name + "：你今天回来得刚刚好。";
        }

        private static string EmotionText(string code) => code switch
        {
            "BRAVE" => "勇敢",
            "STEADY" => "安定",
            "WARM" => "温暖",
            _ => "平静"
        };

        private static Color Hex(string value)
        {
            ColorUtility.TryParseHtmlString("#" + value, out Color color);
            return color;
        }
    }

    internal static class RuntimeRoundedSprite
    {
        private static Sprite cached;

        public static Sprite Create(int radius)
        {
            if (cached != null) return cached;
            const int size = 64;
            Texture2D texture = new Texture2D(size, size, TextureFormat.RGBA32, false);
            texture.name = "RuntimeRoundedRect";
            texture.wrapMode = TextureWrapMode.Clamp;
            for (int y = 0; y < size; y++)
            {
                for (int x = 0; x < size; x++)
                {
                    float dx = Mathf.Max(0f, Mathf.Abs(x - (size - 1) / 2f) - (size / 2f - radius));
                    float dy = Mathf.Max(0f, Mathf.Abs(y - (size - 1) / 2f) - (size / 2f - radius));
                    float alpha = Mathf.Clamp01(radius - Mathf.Sqrt(dx * dx + dy * dy) + 1f);
                    texture.SetPixel(x, y, new Color(1f, 1f, 1f, alpha));
                }
            }
            texture.Apply();
            cached = Sprite.Create(texture, new Rect(0, 0, size, size), new Vector2(0.5f, 0.5f), 100f,
                0, SpriteMeshType.FullRect, new Vector4(radius, radius, radius, radius));
            return cached;
        }
    }
}

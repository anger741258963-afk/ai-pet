using System;

namespace VirtualAIPet
{
    [Serializable] public class DeviceLoginRequest { public string deviceId; public string nickname; }
    [Serializable] public class UserView { public string userNo; public string nickname; public string locale; public string timezone; public bool newUser; public string accessToken; }
    [Serializable] public class DevOwnerTokenView { public string accessToken; }
    [Serializable] public class MockPasswordRequest { public string account; public string password; public string nickname; }
    [Serializable] public class AdoptRequest { public string userNo; public string species; public string name; }
    [Serializable] public class PetView { public string petNo; public string species; public string name; public string growthStage; public string chapterId; public int chapterCycle; }
    [Serializable] public class StateView
    {
        public string petNo;
        public string location;
        public string action;
        public string status;
        public int energy;
        public int mood;
        public string stateStartedAt;
        public string stateExpectedEndAt;
        public string nextEventTime;
        public ProactiveMessageView proactiveMessage;
        public PendingDecisionView pendingDecision;
        public DisplayStateView displayState;
    }
    [Serializable] public class DisplayStateView { public string title; public string description; public string expectedReturnText; }
    [Serializable] public class QuickReplyView { public string code; public string text; }
    [Serializable] public class PendingDecisionView
    {
        public long eventRecordId;
        public string eventId;
        public string type;
        public string content;
        public string deadlineAt;
        public QuickReplyView[] quickReplies;
    }
    [Serializable] public class EventOption { public string optionId; public string text; }
    [Serializable] public class EventView
    {
        public long recordId;
        public string eventId;
        public int dayIndex;
        public string title;
        public string description;
        public string status;
        public EventOption[] options;
        public string userChoice;
        public string petDecision;
        public string resultText;
    }
    [Serializable] public class ChoiceRequest { public string optionId; }
    [Serializable] public class DiaryView { public string date; public string title; public string content; public string emotion; public bool read; }
    [Serializable] public class DiarySummaryView
    {
        public string diaryDate;
        public string title;
        public string preview;
        public string generationStatus;
        public bool hasPetEvent;
        public bool hasUserEvent;
    }
    [Serializable] public class DiaryDetailView
    {
        public string diaryDate;
        public string title;
        public string content;
        public string emotion;
        public string generationStatus;
        public string createdAt;
    }
    [Serializable] public class DiaryListView { public DiarySummaryView[] items; public DiaryView[] diaries; }
    [Serializable] public class ProgressView { public string petNo; public int completedDays; public int currentDay; public int totalDays; public string[] completedEventIds; }
    [Serializable] public class ChoiceResult
    {
        public EventView @event;
        public StateView state;
        public DiaryView diary;
        public string[] memories;
        public string[] rewards;
    }
    [Serializable] public class AdvanceRequest { public int minutes; }
    [Serializable] public class ApiError { public int status; public string message; public string path; }
    [Serializable] public class AiStatusView { public bool enabled; public string provider; public string model; public int dailyReplyLimit; }
    [Serializable] public class PetReplyRequest { public string message; public string requestId; }
    [Serializable] public class DevClockRequest { public string now; }
    [Serializable] public class PetReplyView
    {
        public string reply;
        public string generationStatus;
        public string model;
        public int remainingReplies;
        public bool memoryCreated;
        public string lifeState;
        public string suggestedAction;
    }
    [Serializable] public class ProactiveMessageView
    {
        public long messageId;
        public string type;
        public string content;
        public long relatedMemoryId;
        public string createdAt;
    }
    [Serializable] public class ChatMessageView { public long messageId; public string role; public string content; public string messageType; public string createdAt; }
    [Serializable] public class ChatHistoryView { public string petNo; public string lifeState; public ChatMessageView[] messages; }
}

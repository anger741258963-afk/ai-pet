using System.Collections.Generic;
using System.Linq;
using UnityEditor;
using UnityEditor.Animations;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.SceneManagement;
using VirtualAIPet;

public static class PetAnimationAssetBuilder
{
    private const string CatModelPath = "Assets/ThirdParty/Cat.fbx";
    private const string DogModelPath = "Assets/ThirdParty/Dog.fbx";
    private const string OutputFolder = "Assets/Game/Animations/Pets";
    private const string ShowcaseScenePath = "Assets/Game/Scenes/AnimationShowcase.unity";

    [MenuItem("Virtual AI Pet/Build Pet Animation Assets")]
    public static void BuildAssets()
    {
        EnsureFolder("Assets/Game/Animations");
        EnsureFolder(OutputFolder);
        EnsureFolder("Assets/Game/Scenes");
        BuildController(CatModelPath, OutputFolder + "/CatAnimator.controller");
        BuildController(DogModelPath, OutputFolder + "/DogAnimator.controller");
        BuildShowcase();
        AssetDatabase.SaveAssets();
        AssetDatabase.Refresh();
        Audit();
    }

    [MenuItem("Virtual AI Pet/Audit Pet Animation Assets")]
    public static void Audit()
    {
        AuditModel(CatModelPath);
        AuditModel(DogModelPath);
    }

    private static void BuildController(string modelPath, string controllerPath)
    {
        RuntimeAnimatorController existing = AssetDatabase.LoadAssetAtPath<RuntimeAnimatorController>(controllerPath);
        if (existing != null) AssetDatabase.DeleteAsset(controllerPath);
        AnimatorController controller = AnimatorController.CreateAnimatorControllerAtPath(controllerPath);
        controller.AddParameter("PetMotion", AnimatorControllerParameterType.Int);
        controller.AddParameter("Celebrate", AnimatorControllerParameterType.Trigger);

        Dictionary<string, AnimationClip> clips = Clips(modelPath);
        AnimatorStateMachine machine = controller.layers[0].stateMachine;
        AnimatorState idle = AddState(machine, "Idle", clips, "AnimalArmature|Idle", new Vector3(280f, 40f));
        AnimatorState eating = AddState(machine, "Eating", clips, "AnimalArmature|Idle_Eating", new Vector3(510f, 40f));
        AnimatorState walk = AddState(machine, "Walk", clips, "AnimalArmature|Walk", new Vector3(510f, 120f));
        AnimatorState run = AddState(machine, "Run", clips, "AnimalArmature|Run", new Vector3(510f, 200f));
        AnimatorState jumpStart = AddState(machine, "JumpStart", clips, "AnimalArmature|Jump_Start", new Vector3(510f, 280f));
        AnimatorState jumpLoop = AddState(machine, "JumpLoop", clips, "AnimalArmature|Jump_Loop", new Vector3(740f, 280f));
        machine.defaultState = idle;

        // These project-side transitions keep the intended showcase motions looping
        // even if the protected FBX importer has loop flags disabled.
        AddLoopTransition(idle);
        AddLoopTransition(eating);
        AddLoopTransition(walk);
        AddLoopTransition(run);
        AddLoopTransition(jumpLoop);

        AddMotionTransition(machine, idle, 0);
        AddMotionTransition(machine, eating, 1);
        AddMotionTransition(machine, walk, 2);
        AddMotionTransition(machine, run, 3);
        AddMotionTransition(machine, jumpLoop, 5);
        AnimatorStateTransition celebrate = machine.AddAnyStateTransition(jumpStart);
        celebrate.hasExitTime = false;
        celebrate.hasFixedDuration = true;
        celebrate.duration = 0.12f;
        celebrate.AddCondition(AnimatorConditionMode.If, 0f, "Celebrate");
        AnimatorStateTransition returnToIdle = jumpStart.AddTransition(idle);
        returnToIdle.hasExitTime = true;
        returnToIdle.exitTime = 0.96f;
        returnToIdle.hasFixedDuration = true;
        returnToIdle.duration = 0.12f;
        returnToIdle.canTransitionToSelf = false;
        EditorUtility.SetDirty(controller);
    }

    private static AnimatorState AddState(AnimatorStateMachine machine, string stateName,
        Dictionary<string, AnimationClip> clips, string clipName, Vector3 position)
    {
        if (!clips.TryGetValue(clipName, out AnimationClip clip))
        {
            throw new System.InvalidOperationException("Missing clip " + clipName + " in " + clipName);
        }
        AnimatorState state = machine.AddState(stateName, position);
        state.motion = clip;
        state.writeDefaultValues = false;
        return state;
    }

    private static void AddMotionTransition(AnimatorStateMachine machine, AnimatorState destination, int motion)
    {
        AnimatorStateTransition transition = machine.AddAnyStateTransition(destination);
        transition.hasExitTime = false;
        transition.hasFixedDuration = true;
        transition.duration = 0.16f;
        transition.canTransitionToSelf = false;
        transition.AddCondition(AnimatorConditionMode.Equals, motion, "PetMotion");
    }

    private static void AddLoopTransition(AnimatorState state)
    {
        AnimatorStateTransition transition = state.AddTransition(state);
        transition.hasExitTime = true;
        transition.exitTime = 0.99f;
        transition.hasFixedDuration = true;
        transition.duration = 0.08f;
        transition.canTransitionToSelf = true;
    }

    private static Dictionary<string, AnimationClip> Clips(string modelPath)
    {
        return AssetDatabase.LoadAllAssetsAtPath(modelPath)
            .OfType<AnimationClip>()
            .Where(clip => !clip.name.StartsWith("__preview__"))
            .ToDictionary(clip => clip.name, clip => clip);
    }

    private static void AuditModel(string modelPath)
    {
        ModelImporter importer = AssetImporter.GetAtPath(modelPath) as ModelImporter;
        if (importer == null)
        {
            Debug.LogError("PET_ANIMATION_AUDIT missing importer: " + modelPath);
            return;
        }
        Debug.Log("PET_ANIMATION_AUDIT model=" + modelPath + " rig=" + importer.animationType
            + " avatarValid=" + (AssetDatabase.LoadAssetAtPath<GameObject>(modelPath)?.GetComponent<Animator>() != null)
            + " rootMotionBone=" + (string.IsNullOrEmpty(importer.humanDescription.rootMotionBoneName) ? "none" : importer.humanDescription.rootMotionBoneName));
        foreach (AnimationClip clip in Clips(modelPath).Values.OrderBy(clip => clip.name))
        {
            bool rootMotion = clip.hasRootCurves || clip.hasMotionCurves;
            Debug.Log("PET_ANIMATION_CLIP model=" + modelPath + " name=" + clip.name
                + " duration=" + clip.length.ToString("F3") + " loop=" + clip.isLooping + " rootMotion=" + rootMotion);
        }
    }

    private static void BuildShowcase()
    {
        Scene scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
        Camera camera = new GameObject("Main Camera", typeof(Camera)).GetComponent<Camera>();
        camera.tag = "MainCamera";
        camera.transform.position = new Vector3(0f, 1.35f, 5.8f);
        camera.transform.LookAt(new Vector3(0f, 1f, 0f));
        camera.backgroundColor = new Color(0.95f, 0.92f, 0.85f);
        Light light = new GameObject("Showcase Light", typeof(Light)).GetComponent<Light>();
        light.type = LightType.Directional;
        light.intensity = 1.1f;
        light.transform.rotation = Quaternion.Euler(42f, -35f, 0f);
        GameObject app = new GameObject("AnimationShowcase");
        PetAnimationShowcase showcase = app.AddComponent<PetAnimationShowcase>();
        showcase.catPrefab = AssetDatabase.LoadAssetAtPath<GameObject>(CatModelPath);
        showcase.dogPrefab = AssetDatabase.LoadAssetAtPath<GameObject>(DogModelPath);
        showcase.catAnimatorController = AssetDatabase.LoadAssetAtPath<RuntimeAnimatorController>(OutputFolder + "/CatAnimator.controller");
        showcase.dogAnimatorController = AssetDatabase.LoadAssetAtPath<RuntimeAnimatorController>(OutputFolder + "/DogAnimator.controller");
        EditorSceneManager.SaveScene(scene, ShowcaseScenePath);
    }

    private static void EnsureFolder(string path)
    {
        string[] parts = path.Split('/');
        string current = parts[0];
        for (int index = 1; index < parts.Length; index++)
        {
            string next = current + "/" + parts[index];
            if (!AssetDatabase.IsValidFolder(next)) AssetDatabase.CreateFolder(current, parts[index]);
            current = next;
        }
    }
}

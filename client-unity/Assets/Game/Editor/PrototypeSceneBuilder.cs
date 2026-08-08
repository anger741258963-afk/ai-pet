using UnityEditor;
using UnityEditor.Build;
using UnityEditor.Build.Reporting;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.SceneManagement;
using VirtualAIPet;

public static class PrototypeSceneBuilder
{
    [MenuItem("Virtual AI Pet/Build Prototype Scene")]
    public static void Build()
    {
        // Controllers and the local-only showcase are project-owned assets, built before
        // this method creates the production scene as the active scene.
        PetAnimationAssetBuilder.BuildAssets();
        EnsureFolder("Assets/Game/Scenes");
        EnsureFolder("Assets/Game/Art");

        Scene scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
        scene.name = "PetSmokeTest";

        Camera camera = new GameObject("Main Camera", typeof(Camera), typeof(AudioListener)).GetComponent<Camera>();
        camera.tag = "MainCamera";
        camera.transform.position = new Vector3(0f, 1.35f, 5.8f);
        camera.transform.rotation = Quaternion.Euler(4f, 180f, 0f);
        camera.clearFlags = CameraClearFlags.SolidColor;
        camera.backgroundColor = ColorUtility.TryParseHtmlString("#D8E7DF", out Color sky) ? sky : Color.gray;
        camera.fieldOfView = 34f;

        Light sun = new GameObject("Soft Sun", typeof(Light)).GetComponent<Light>();
        sun.type = LightType.Directional;
        sun.intensity = 0.85f;
        sun.color = ColorUtility.TryParseHtmlString("#FFF1CE", out Color sunColor) ? sunColor : Color.white;
        sun.transform.rotation = Quaternion.Euler(42f, -35f, 0f);

        Light fill = new GameObject("Lake Fill", typeof(Light)).GetComponent<Light>();
        fill.type = LightType.Point;
        fill.intensity = 1.15f;
        fill.range = 12f;
        fill.color = ColorUtility.TryParseHtmlString("#9BD7D0", out Color fillColor) ? fillColor : Color.cyan;
        fill.transform.position = new Vector3(-3f, 3f, 2f);

        GameObject world = new GameObject("WorldEnvironment");

        Material ground = CreateMaterial("Ground", "#AAC8A9");
        Material lake = CreateMaterial("Lake", "#75B7B2");
        Material wood = CreateMaterial("Wood", "#9B7052");
        Material roof = CreateMaterial("Roof", "#D06F54");
        Material glow = CreateMaterial("Glow", "#6CCBE7");

        Cube("Ground", new Vector3(0f, -0.3f, 0f), new Vector3(18f, 0.5f, 14f), ground).transform.SetParent(world.transform);
        Cube("Lake", new Vector3(-4.8f, -0.02f, -1.4f), new Vector3(6f, 0.08f, 8f), lake).transform.SetParent(world.transform);
        Cube("Cabin", new Vector3(3.8f, 1.2f, -2.2f), new Vector3(4f, 3f, 2.8f), wood).transform.SetParent(world.transform);
        GameObject cabinRoof = Cube("Cabin Roof", new Vector3(3.8f, 3.0f, -2.2f), new Vector3(4.8f, 0.45f, 3.5f), roof);
        cabinRoof.transform.SetParent(world.transform);
        cabinRoof.transform.rotation = Quaternion.Euler(0f, 0f, -10f);

        for (int i = 0; i < 6; i++)
        {
            float x = -7f + i * 2.5f;
            float z = -4.8f - (i % 2) * 0.8f;
            GameObject trunk = Cube("Tree Trunk " + i, new Vector3(x, 1.1f, z), new Vector3(0.35f, 2.7f, 0.35f), wood);
            trunk.transform.SetParent(world.transform);
            GameObject crown = GameObject.CreatePrimitive(PrimitiveType.Sphere);
            crown.name = "Tree Crown " + i;
            crown.transform.SetParent(world.transform);
            crown.transform.position = new Vector3(x, 3.0f, z);
            crown.transform.localScale = new Vector3(1.6f, 2.2f, 1.6f);
            crown.GetComponent<Renderer>().sharedMaterial = ground;
        }

        GameObject blueLight = GameObject.CreatePrimitive(PrimitiveType.Sphere);
        blueLight.name = "Blue Light";
        blueLight.transform.SetParent(world.transform);
        blueLight.transform.position = new Vector3(-1.8f, 1.6f, -2f);
        blueLight.transform.localScale = Vector3.one * 0.16f;
        blueLight.GetComponent<Renderer>().sharedMaterial = glow;
        Light clueLight = blueLight.AddComponent<Light>();
        clueLight.color = glow.color;
        clueLight.intensity = 4f;
        clueLight.range = 3f;

        GameObject app = new GameObject("Virtual AI Pet App");
        AppController controller = app.AddComponent<AppController>();
        controller.catPrefab = AssetDatabase.LoadAssetAtPath<GameObject>("Assets/ThirdParty/Cat.fbx");
        controller.dogPrefab = AssetDatabase.LoadAssetAtPath<GameObject>("Assets/ThirdParty/Dog.fbx");
        controller.catAnimatorController = AssetDatabase.LoadAssetAtPath<RuntimeAnimatorController>(
            "Assets/Game/Animations/Pets/CatAnimator.controller");
        controller.dogAnimatorController = AssetDatabase.LoadAssetAtPath<RuntimeAnimatorController>(
            "Assets/Game/Animations/Pets/DogAnimator.controller");
        if (controller.catPrefab == null || controller.dogPrefab == null
            || controller.catAnimatorController == null || controller.dogAnimatorController == null)
        {
            throw new System.InvalidOperationException("Pet FBX files and project-side Animator controllers must exist.");
        }

        string scenePath = "Assets/Game/Scenes/PetSmokeTest.unity";
        EditorSceneManager.SaveScene(scene, scenePath);
        EditorBuildSettings.scenes = new[] { new EditorBuildSettingsScene(scenePath, true) };

        PlayerSettings.productName = "VirtualAIPet";
        PlayerSettings.companyName = "VirtualAIPet";
        PlayerSettings.defaultInterfaceOrientation = UIOrientation.Portrait;
        PlayerSettings.allowedAutorotateToLandscapeLeft = false;
        PlayerSettings.allowedAutorotateToLandscapeRight = false;
        PlayerSettings.allowedAutorotateToPortrait = true;
        PlayerSettings.allowedAutorotateToPortraitUpsideDown = false;
        PlayerSettings.SetApplicationIdentifier(NamedBuildTarget.Standalone, "com.virtualaipet.prototype");
        PlayerSettings.SetApplicationIdentifier(NamedBuildTarget.iOS, "com.virtualaipet.prototype");
        PlayerSettings.SetApiCompatibilityLevel(NamedBuildTarget.Standalone, ApiCompatibilityLevel.NET_Standard);
        PlayerSettings.SetApiCompatibilityLevel(NamedBuildTarget.iOS, ApiCompatibilityLevel.NET_Standard);
        PlayerSettings.insecureHttpOption = InsecureHttpOption.AlwaysAllowed;

        EditorUserBuildSettings.SwitchActiveBuildTarget(BuildTargetGroup.Standalone, BuildTarget.StandaloneOSX);
        AssetDatabase.SaveAssets();
        Debug.Log("Virtual AI Pet prototype scene created at " + scenePath);
    }

    public static void BuildMacPrototype()
    {
        Build();
        const string output = "Builds/macOS/VirtualAIPet.app";
        System.IO.Directory.CreateDirectory("Builds/macOS");
        BuildPlayerOptions options = new BuildPlayerOptions
        {
            scenes = new[] { "Assets/Game/Scenes/PetSmokeTest.unity" },
            locationPathName = output,
            target = BuildTarget.StandaloneOSX,
            options = BuildOptions.None
        };
        BuildReport report = BuildPipeline.BuildPlayer(options);
        if (report.summary.result != BuildResult.Succeeded)
        {
            throw new System.InvalidOperationException("macOS build failed: " + report.summary.result);
        }
        Debug.Log("Virtual AI Pet macOS build created at " + output);
    }

    private static GameObject Cube(string name, Vector3 position, Vector3 scale, Material material)
    {
        GameObject value = GameObject.CreatePrimitive(PrimitiveType.Cube);
        value.name = name;
        value.transform.position = position;
        value.transform.localScale = scale;
        value.GetComponent<Renderer>().sharedMaterial = material;
        return value;
    }

    private static Material CreateMaterial(string name, string hex)
    {
        string path = "Assets/Game/Art/" + name + ".mat";
        Material existing = AssetDatabase.LoadAssetAtPath<Material>(path);
        if (existing != null) return existing;

        Shader shader = Shader.Find("Standard");
        Material material = new Material(shader) { name = name };
        if (ColorUtility.TryParseHtmlString(hex, out Color color)) material.color = color;
        AssetDatabase.CreateAsset(material, path);
        return material;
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

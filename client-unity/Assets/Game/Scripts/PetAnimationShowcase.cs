using UnityEngine;

namespace VirtualAIPet
{
    /** Local-only scene tool. It is not included in the formal build scene list. */
    public sealed class PetAnimationShowcase : MonoBehaviour
    {
        public GameObject catPrefab;
        public GameObject dogPrefab;
        public RuntimeAnimatorController catAnimatorController;
        public RuntimeAnimatorController dogAnimatorController;

        private GameObject pet;
        private PetAnimationController animationController;
        private string species = "CAT";
        private bool paused;
        private bool rootMotion;
        private Vector3 startPosition;

        private void Start() => Spawn("CAT");

        private void OnGUI()
        {
            GUI.Box(new Rect(20f, 20f, 280f, 365f), "AnimationShowcase (local/dev)");
            GUI.Label(new Rect(40f, 55f, 240f, 24f), "物种：" + (species == "CAT" ? "猫" : "狗"));
            GUI.Label(new Rect(40f, 80f, 240f, 24f), "当前动画：" + (animationController?.CurrentMotion ?? "-"));
            if (GUI.Button(new Rect(40f, 115f, 105f, 30f), "猫")) Spawn("CAT");
            if (GUI.Button(new Rect(155f, 115f, 105f, 30f), "狗")) Spawn("DOG");
            MotionButton("Idle", 155f, () => animationController.PlayIdle());
            MotionButton("Idle_Eating", 190f, () => animationController.PlayEating());
            MotionButton("Walk", 225f, () => animationController.PlayWalk());
            MotionButton("Run", 260f, () => animationController.PlayRun());
            MotionButton("Jump_Start", 295f, () => animationController.PlayCelebrate());
            MotionButton("Jump_Loop", 330f, () => animationController.PlayJumpLoop());
            if (GUI.Button(new Rect(40f, 365f, 105f, 30f), paused ? "继续" : "暂停"))
            {
                paused = !paused;
                if (animationController != null) animationController.GetComponentInChildren<Animator>().speed = paused ? 0f : 1f;
            }
            if (GUI.Button(new Rect(155f, 365f, 105f, 30f), rootMotion ? "关闭 Root Motion" : "Root Motion"))
            {
                rootMotion = !rootMotion;
                animationController?.SetRootMotionForPreview(rootMotion);
            }
            if (GUI.Button(new Rect(40f, 400f, 220f, 30f), "重置模型位置")) ResetPosition();
        }

        private void MotionButton(string label, float y, System.Action action)
        {
            if (GUI.Button(new Rect(40f, y, 220f, 30f), label)) action?.Invoke();
        }

        private void Spawn(string nextSpecies)
        {
            if (pet != null) Destroy(pet);
            species = nextSpecies;
            GameObject prefab = species == "DOG" ? dogPrefab : catPrefab;
            pet = Instantiate(prefab, Vector3.zero, Quaternion.identity);
            Animator animator = pet.GetComponentInChildren<Animator>();
            if (animator == null) animator = pet.AddComponent<Animator>();
            animator.runtimeAnimatorController = species == "DOG" ? dogAnimatorController : catAnimatorController;
            animator.applyRootMotion = false;
            animationController = pet.AddComponent<PetAnimationController>();
            animationController.Bind(animator);
            Normalize(pet);
            startPosition = pet.transform.position;
            paused = false;
            rootMotion = false;
        }

        private void ResetPosition()
        {
            if (pet == null) return;
            pet.transform.position = startPosition;
            pet.transform.rotation = Quaternion.identity;
            animationController?.ResetToIdle();
        }

        private static void Normalize(GameObject model)
        {
            Renderer[] renderers = model.GetComponentsInChildren<Renderer>();
            if (renderers.Length == 0) return;
            Bounds bounds = renderers[0].bounds;
            for (int index = 1; index < renderers.Length; index++) bounds.Encapsulate(renderers[index].bounds);
            float largest = Mathf.Max(bounds.size.x, bounds.size.y, bounds.size.z);
            model.transform.localScale *= largest > 0.001f ? 2f / largest : 1f;
            bounds = renderers[0].bounds;
            for (int index = 1; index < renderers.Length; index++) bounds.Encapsulate(renderers[index].bounds);
            model.transform.position = new Vector3(-bounds.center.x, -bounds.min.y, -bounds.center.z);
        }
    }
}

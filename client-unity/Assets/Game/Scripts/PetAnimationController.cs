using UnityEngine;

namespace VirtualAIPet
{
    /** Product-facing animation API. Screens never need to know an imported FBX clip name. */
    public sealed class PetAnimationController : MonoBehaviour
    {
        private static readonly int Idle = Animator.StringToHash("Base Layer.Idle");
        private static readonly int Eating = Animator.StringToHash("Base Layer.Eating");
        private static readonly int Walk = Animator.StringToHash("Base Layer.Walk");
        private static readonly int Run = Animator.StringToHash("Base Layer.Run");
        private static readonly int JumpStart = Animator.StringToHash("Base Layer.JumpStart");
        private static readonly int JumpLoop = Animator.StringToHash("Base Layer.JumpLoop");
        private static readonly int PetMotion = Animator.StringToHash("PetMotion");
        private static readonly int Celebrate = Animator.StringToHash("Celebrate");

        private Animator animator;
        public string CurrentMotion { get; private set; } = "Idle";

        private void LateUpdate()
        {
            if (animator == null || animator.runtimeAnimatorController == null) return;
            AnimatorStateInfo state = animator.GetCurrentAnimatorStateInfo(0);
            if (state.IsName("Base Layer.Idle")) CurrentMotion = "Idle";
        }

        public void Bind(Animator value)
        {
            animator = value;
            if (animator == null) return;
            animator.applyRootMotion = false;
            ResetToIdle();
        }

        public void PlayIdle() => CrossFade(Idle, "Idle", 0);
        public void PlayEating() => CrossFade(Eating, "Eating", 1);
        public void PlayWalk() => CrossFade(Walk, "Walk", 2);
        public void PlayRun() => CrossFade(Run, "Run", 3);
        public void PlayCelebrate()
        {
            if (animator == null || !animator.isActiveAndEnabled) return;
            animator.SetInteger(PetMotion, 4);
            animator.SetTrigger(Celebrate);
            animator.CrossFade(JumpStart, 0.16f, 0, 0f);
            CurrentMotion = "JumpStart";
        }
        public void PlayJumpLoop() => CrossFade(JumpLoop, "JumpLoop", 5);
        public void ResetToIdle() => PlayIdle();

        public void SetRootMotionForPreview(bool enabled)
        {
            if (animator != null) animator.applyRootMotion = enabled;
        }

        private void CrossFade(int stateHash, string motion, int motionValue)
        {
            if (animator == null || !animator.isActiveAndEnabled) return;
            animator.SetInteger(PetMotion, motionValue);
            animator.CrossFade(stateHash, 0.16f, 0, 0f);
            CurrentMotion = motion;
        }
    }
}

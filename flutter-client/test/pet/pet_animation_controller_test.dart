import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_controller.dart';
import 'package:virtual_ai_pet/pet/animation/pet_animation_state.dart';

void main() {
  test('mood transitions map 0, 1 and 2 to idle, happy and sad', () {
    final controller = PetAnimationController();

    for (final value in [0, 1, 2]) {
      controller.setMood(PetMood.fromValue(value));
      expect(controller.mood.value, value);
    }
  });

  test('sleep overrides base animation and restores the previous mood', () {
    final controller = PetAnimationController()..setMood(PetMood.sad);

    controller.setSleeping(true);
    expect(controller.baseAnimation, PetBaseAnimation.sleep);
    expect(controller.sleeping, isTrue);

    controller.setSleeping(false);
    expect(controller.baseAnimation, PetBaseAnimation.sad);
    expect(controller.mood, PetMood.sad);
  });

  test('talking state starts and stops without replacing mood', () {
    final controller = PetAnimationController()..setMood(PetMood.happy);

    controller.setTalking(true);
    expect(controller.talking, isTrue);
    controller.setTalking(false);
    expect(controller.talking, isFalse);
    expect(controller.mood, PetMood.happy);
  });

  test('sleeping and outing reject a reply-reveal talking signal', () {
    final controller = PetAnimationController()..showSleeping();
    controller.beginReplyReveal();
    expect(controller.talking, isFalse);

    controller.showOuting();
    controller.beginReplyReveal();
    expect(controller.talking, isFalse);
    expect(controller.state, PetVisualState.outing);
  });

  test('tap and blink are repeatable one-shot signals while awake', () {
    final controller = PetAnimationController();

    controller.tap();
    controller.blink();
    expect(controller.tapRevision, 1);
    expect(controller.blinkRevision, 1);

    controller.setSleeping(true);
    controller.tap();
    controller.blink();
    expect(controller.tapRevision, 1);
    expect(controller.blinkRevision, 1);
  });

  test('dispose prevents timers or late callers from changing state', () {
    final controller = PetAnimationController();
    controller.dispose();

    controller
      ..setMood(PetMood.sad)
      ..setTalking(true)
      ..setSleeping(true)
      ..tap()
      ..blink();

    expect(controller.isDisposed, isTrue);
    expect(controller.mood, PetMood.idle);
    expect(controller.tapRevision, 0);
    expect(controller.blinkRevision, 0);
  });
}

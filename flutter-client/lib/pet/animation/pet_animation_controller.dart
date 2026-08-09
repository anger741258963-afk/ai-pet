import 'package:flutter/foundation.dart';

import 'pet_animation_state.dart';

class PetAnimationController extends ChangeNotifier {
  PetMood _mood = PetMood.idle;
  bool _talking = false;
  bool _sleeping = false;
  bool _outing = false;
  PetVisualState _state = PetVisualState.idle;
  int _tapRevision = 0;
  int _blinkRevision = 0;
  bool _disposed = false;

  PetMood get mood => _mood;
  bool get talking => _talking;
  bool get sleeping => _sleeping;
  bool get outing => _outing;
  PetVisualState get state => _state;
  int get tapRevision => _tapRevision;
  int get blinkRevision => _blinkRevision;
  bool get isDisposed => _disposed;

  PetBaseAnimation get baseAnimation => _sleeping
      ? PetBaseAnimation.sleep
      : switch (_mood) {
          PetMood.idle => PetBaseAnimation.idle,
          PetMood.happy => PetBaseAnimation.happy,
          PetMood.sad => PetBaseAnimation.sad,
        };

  void setMood(PetMood value) {
    if (_disposed) return;
    final nextState = switch (value) {
      PetMood.idle => PetVisualState.idle,
      PetMood.happy => PetVisualState.happy,
      PetMood.sad => PetVisualState.sad,
    };
    _update(
      mood: value,
      talking: false,
      outing: false,
      state: _sleeping ? null : nextState,
    );
  }

  void setTalking(bool value) {
    if (_disposed || _talking == value || (value && (_sleeping || _outing))) {
      return;
    }
    _talking = value;
    if (!_sleeping) {
      _state = value ? PetVisualState.talking : _stateForMood(_mood);
    }
    notifyListeners();
  }

  void setSleeping(bool value) {
    if (_disposed || _sleeping == value) return;
    _sleeping = value;
    if (value) {
      _talking = false;
      _outing = false;
    }
    _state = value ? PetVisualState.sleeping : _stateForMood(_mood);
    notifyListeners();
  }

  void tap() {
    if (_disposed || _sleeping) return;
    _tapRevision++;
    notifyListeners();
  }

  void blink() {
    if (_disposed || _sleeping) return;
    _blinkRevision++;
    notifyListeners();
  }

  void showIdle() => _show(PetVisualState.idle);
  void showWatchingUser() => _show(PetVisualState.watchingUser);
  void showThinking() => _show(PetVisualState.thinking);

  /// Only a visible new reply may start mouth movement. Static bubbles are
  /// content, not a speech-lifecycle signal.
  void beginReplyReveal() => setTalking(true);
  void endReplyReveal() => setTalking(false);
  void showTalking() => beginReplyReveal();
  void showHappy() => _show(PetVisualState.happy);
  void showSad() => _show(PetVisualState.sad);
  void showSleeping() => _show(PetVisualState.sleeping);
  void showOuting() => _show(PetVisualState.outing);

  void _show(PetVisualState value) {
    if (_disposed) return;
    switch (value) {
      case PetVisualState.happy:
        _update(
          mood: PetMood.happy,
          talking: false,
          sleeping: false,
          outing: false,
          state: value,
        );
      case PetVisualState.sad:
        _update(
          mood: PetMood.sad,
          talking: false,
          sleeping: false,
          outing: false,
          state: value,
        );
      case PetVisualState.talking:
        beginReplyReveal();
      case PetVisualState.sleeping:
        _update(talking: false, sleeping: true, outing: false, state: value);
      case PetVisualState.idle:
      case PetVisualState.watchingUser:
      case PetVisualState.thinking:
      case PetVisualState.outing:
        _update(
          mood: PetMood.idle,
          talking: false,
          sleeping: false,
          outing: value == PetVisualState.outing,
          state: value,
        );
    }
  }

  void _update({
    PetMood? mood,
    bool? talking,
    bool? sleeping,
    bool? outing,
    PetVisualState? state,
  }) {
    final nextMood = mood ?? _mood;
    final nextTalking = talking ?? _talking;
    final nextSleeping = sleeping ?? _sleeping;
    final nextOuting = outing ?? _outing;
    final nextState = state ?? _state;
    if (_mood == nextMood &&
        _talking == nextTalking &&
        _sleeping == nextSleeping &&
        _outing == nextOuting &&
        _state == nextState) {
      return;
    }
    _mood = nextMood;
    _talking = nextTalking;
    _sleeping = nextSleeping;
    _outing = nextOuting;
    _state = nextState;
    notifyListeners();
  }

  PetVisualState _stateForMood(PetMood value) => switch (value) {
    PetMood.idle => PetVisualState.idle,
    PetMood.happy => PetVisualState.happy,
    PetMood.sad => PetVisualState.sad,
  };

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }
}

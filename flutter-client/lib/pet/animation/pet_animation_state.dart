enum PetMood {
  idle,
  happy,
  sad;

  factory PetMood.fromValue(int value) => switch (value) {
    1 => PetMood.happy,
    2 => PetMood.sad,
    _ => PetMood.idle,
  };

  int get value => switch (this) {
    PetMood.idle => 0,
    PetMood.happy => 1,
    PetMood.sad => 2,
  };
}

enum PetBaseAnimation { idle, happy, sad, sleep }

/// Compatibility states used by the existing screens and server presentation
/// mapping. They are translated to the smaller native animation contract.
enum PetVisualState {
  idle,
  watchingUser,
  thinking,
  talking,
  happy,
  sad,
  sleeping,
  outing,
}

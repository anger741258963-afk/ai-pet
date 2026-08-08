enum PetType {
  dog('DOG', '小狗'),
  cat('CAT', '小猫');

  const PetType(this.apiValue, this.label);

  final String apiValue;
  final String label;

  /// A response from an older server did not include a type; those pets keep
  /// the historical DOG presentation instead of failing to render.
  static PetType fromApiValue(String? value) =>
      switch (value?.trim().toUpperCase()) {
        'CAT' => PetType.cat,
        _ => PetType.dog,
      };
}

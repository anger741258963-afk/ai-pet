import 'package:flutter_test/flutter_test.dart';
import 'package:virtual_ai_pet/features/adoption/adoption_page.dart';

void main() {
  test('empty and overlong pet names are rejected', () {
    expect(validatePetName(''), isNotNull);
    expect(validatePetName('   '), isNotNull);
    expect(validatePetName('十六字符以内的名字'), isNull);
    expect(validatePetName('这是一个明显超过十六个字符限制的宠物名字'), isNotNull);
  });
}

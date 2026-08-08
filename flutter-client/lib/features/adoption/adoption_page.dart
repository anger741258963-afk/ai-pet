import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/widgets/common_widgets.dart';
import '../../models/pet_type.dart';
import '../../features/auth/auth_state.dart';
import '../bootstrap/bootstrap_state.dart';
import '../home/pet_state.dart';
import 'pet_type_selector.dart';

String? validatePetName(String rawName, {bool showEmpty = true}) {
  final name = rawName.trim();
  if (name.isEmpty) return showEmpty ? '先给它取一个名字吧。' : null;
  if (name.length > 16) return '名字最多 16 个字符，留一点空间给它的小日子。';
  return null;
}

class AdoptionPage extends StatefulWidget {
  const AdoptionPage({super.key});
  @override
  State<AdoptionPage> createState() => _AdoptionPageState();
}

class _AdoptionPageState extends State<AdoptionPage> {
  final nameController = TextEditingController();
  bool touched = false;
  PetType? petType;

  @override
  void initState() {
    super.initState();
    context.read<AuthState>().adoptionDraft().then((value) {
      if (mounted && value != null) nameController.text = value;
    });
    nameController.addListener(_onNameChanged);
  }

  void _onNameChanged() {
    context.read<AuthState>().saveAdoptionDraft(nameController.text);
    setState(() {});
  }

  @override
  void dispose() {
    nameController.removeListener(_onNameChanged);
    nameController.dispose();
    super.dispose();
  }

  Future<void> adopt() async {
    setState(() => touched = true);
    if (petType == null || validatePetName(nameController.text) != null) return;
    final userNo = context.read<AuthState>().userNo;
    if (userNo == null) {
      return;
    }
    try {
      final adopted = await context.read<PetState>().adopt(
        userNo: userNo,
        petType: petType!,
        name: nameController.text.trim(),
        personality: 'GENTLE',
      );
      if (mounted) {
        await context.read<BootstrapState>().afterAdoption(adopted.petNo);
      }
    } catch (failure) {
      if (!mounted) return;
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(failure.toString())));
    }
  }

  @override
  Widget build(BuildContext context) {
    final busy = context.watch<PetState>().loading;
    final error = validatePetName(nameController.text, showEmpty: touched);
    final valid =
        !busy &&
        petType != null &&
        nameController.text.trim().isNotEmpty &&
        error == null;
    return Scaffold(
      resizeToAvoidBottomInset: true,
      body: SafeArea(
        child: ListView(
          keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
          padding: EdgeInsets.only(
            bottom: 24 + MediaQuery.viewInsetsOf(context).bottom,
          ),
          children: [
            const PageHeader(title: '领养一位新家人', subtitle: '它会在你离开后，继续拥有自己的小日子'),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 20),
              child: WarmCard(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Text(
                      '选择一位新家人',
                      style: Theme.of(context).textTheme.titleLarge,
                    ),
                    const SizedBox(height: 8),
                    Text(
                      '宠物类型会随领养记录保存，之后不能通过再次领养更改。',
                      style: Theme.of(context).textTheme.bodyMedium,
                    ),
                    const SizedBox(height: 20),
                    PetTypeSelector(
                      selected: petType,
                      onChanged: (value) => setState(() => petType = value),
                    ),
                    const SizedBox(height: 20),
                    Text(
                      '给它取个名字',
                      style: Theme.of(context).textTheme.titleLarge,
                    ),
                    const SizedBox(height: 10),
                    TextField(
                      key: const Key('adoption-name-input'),
                      controller: nameController,
                      maxLength: 16,
                      textInputAction: TextInputAction.done,
                      onSubmitted: (_) => valid ? adopt() : null,
                      decoration: InputDecoration(
                        hintText: '输入名字，例如：栗子',
                        errorText: error,
                        counterText: '${nameController.text.length}/16',
                      ),
                    ),
                    const SizedBox(height: 8),
                    ElevatedButton(
                      key: const Key('adopt-button'),
                      onPressed: valid ? adopt : null,
                      child: Text(busy ? '正在领养…' : '确认领养'),
                    ),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

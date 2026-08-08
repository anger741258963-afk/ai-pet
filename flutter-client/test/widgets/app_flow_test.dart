import 'package:flutter_test/flutter_test.dart';

import '../support/app_flow_scenario.dart';

void main() {
  testWidgets(
    'device login through adoption, home, chat, decision and diary',
    runAppFlowScenario,
  );
}

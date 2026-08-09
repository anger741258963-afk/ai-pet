import 'package:flutter/material.dart';

import 'app.dart';
import 'config/app_config.dart';
import 'services/app_services.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final config = AppConfig.fromEnvironment();
  config.validateForStartup();
  config.logDebugConfiguration();
  final services = AppServices.production(config);
  runApp(VirtualPetApp(services: services));
}

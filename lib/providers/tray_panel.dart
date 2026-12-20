import 'package:flutter_riverpod/flutter_riverpod.dart';

class TrayPanelVisible extends Notifier<bool> {
  @override
  bool build() => false;

  void setVisible(bool visible) {
    state = visible;
  }
}

final trayPanelVisibleProvider = NotifierProvider<TrayPanelVisible, bool>(
  TrayPanelVisible.new,
);

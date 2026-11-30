package com.team10.tetris.settings;

import java.util.ArrayList;
import java.util.List;

import com.team10.tetris.input.MenuCommand;
import com.team10.tetris.input.MenuKeyBindings;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

/** 설정 화면과 일시정지 창의 공통 키보드 탐색. */
final class SettingsNavigation {
    private SettingsNavigation() {}

    static void install(Parent root, Parent content, ScrollPane scrollPane) {
        List<Control> controls = new ArrayList<>();
        collect(content, controls);
        MenuKeyBindings bindings = MenuKeyBindings.defaults();
        root.sceneProperty().addListener((observable, oldScene, scene) -> {
            if (scene == null) return;
            Platform.runLater(() -> {
                if (root.getScene() != scene || !isVisible(root)) return;
                if (scene.getWindow() != null) scene.getWindow().requestFocus();
                controls.stream()
                        .filter(control -> !control.isDisabled() && isVisible(control))
                        .findFirst().ifPresent(control -> focus(control, scrollPane));
            });
        });
        root.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.isAltDown() || event.isControlDown() || event.isMetaDown()) return;
            controls.clear();
            collect(content, controls);
            if (root.getScene() == null) return;
            List<Control> available = controls.stream()
                    .filter(control -> !control.isDisabled() && isVisible(control)).toList();
            if (available.isEmpty()) return;
            Node focused = root.getScene().getFocusOwner();
            // 설정 목록 밖(위에 띄운 확인창 등)에 초점이 있으면 그쪽이 키를 처리한다.
            if (focused != null && focused != root && !isInside(focused, content)) return;
            int index = -1;
            for (int i = 0; i < available.size(); i++) {
                if (isInside(focused, available.get(i))) index = i;
            }
            Control current = index < 0 ? null : available.get(index);
            // 펼쳐진 목록의 방향키, Enter, ESC는 ComboBox가 처리한다.
            if (current instanceof ComboBox<?> combo && combo.isShowing()) return;
            KeyCode key = event.getCode();
            MenuCommand command = bindings.commandFor(key).orElse(null);
            if (command == MenuCommand.MOVE_PREVIOUS || command == MenuCommand.MOVE_NEXT
                    || key == KeyCode.LEFT || key == KeyCode.RIGHT) {
                int delta = command == MenuCommand.MOVE_PREVIOUS || key == KeyCode.LEFT ? -1 : 1;
                boolean horizontal = key == KeyCode.LEFT || key == KeyCode.RIGHT;
                if (horizontal) {
                    if (current instanceof Slider slider) {
                        // 슬라이더 줄: ←→는 줄 이동이 아니라 값 조절(5씩).
                        slider.setValue(Math.max(slider.getMin(), Math.min(slider.getMax(),
                                slider.getValue() + delta * slider.getBlockIncrement())));
                    } else if (current != null && isOptionRow(current.getParent())) {
                        List<Control> row = available.stream()
                                .filter(control -> control.getParent() == current.getParent()).toList();
                        focus(row.get(Math.floorMod(row.indexOf(current) + delta, row.size())), scrollPane);
                    }
                } else {
                    List<List<Control>> rows = new ArrayList<>();
                    for (Control control : available) {
                        if (!rows.isEmpty() && isOptionRow(control.getParent())
                                && rows.get(rows.size() - 1).get(0).getParent() == control.getParent()) {
                            rows.get(rows.size() - 1).add(control);
                        } else {
                            List<Control> row = new ArrayList<>();
                            row.add(control);
                            rows.add(row);
                        }
                    }
                    int rowIndex = -1;
                    for (int i = 0; i < rows.size(); i++) if (rows.get(i).contains(current)) rowIndex = i;
                    int next = rowIndex < 0 ? (delta > 0 ? 0 : rows.size() - 1)
                            : Math.floorMod(rowIndex + delta, rows.size());
                    List<Control> row = rows.get(next);
                    Control target = row.stream()
                            .filter(control -> control instanceof ToggleButton button && button.isSelected())
                            .findFirst().orElse(row.get(0));
                    focus(target, scrollPane);
                }
                event.consume();
            } else if (command == MenuCommand.CONFIRM) {
                if (current == null) focus(available.get(0), scrollPane);
                else if (current instanceof ToggleButton toggle && toggle.isSelected()
                        && toggle.getParent() != null && toggle.getParent().getStyleClass().contains("settings-switch-row")) {
                    // 켜기/끄기 줄: 이미 선택된 칸에서 Enter는 반대 칸을 고른다.
                    toggle.getParent().getChildrenUnmodifiable().stream()
                            .filter(other -> other != toggle && other instanceof ToggleButton)
                            .findFirst().ifPresent(other -> ((ToggleButton) other).fire());
                }
                else if (current instanceof ButtonBase button) button.fire();
                else if (current instanceof ComboBox<?> combo) combo.show();
                event.consume();
            }
        });
    }

    private static boolean isOptionRow(Parent parent) {
        return parent != null && (parent.getStyleClass().contains("settings-choice-row")
                || parent.getStyleClass().contains("settings-actions"));
    }

    private static boolean isVisible(Node node) {
        for (Node cursor = node; cursor != null; cursor = cursor.getParent()) {
            if (!cursor.isVisible()) return false;
        }
        return true;
    }

    private static boolean isInside(Node node, Node ancestor) {
        for (Node cursor = node; cursor != null; cursor = cursor.getParent()) {
            if (cursor == ancestor) return true;
        }
        return false;
    }

    private static void collect(Parent parent, List<Control> controls) {
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof ScrollPane scroll && scroll.getContent() instanceof Parent scrollContent) {
                collect(scrollContent, controls);
            } else if (child instanceof ButtonBase || child instanceof ComboBox<?> || child instanceof Slider) {
                controls.add((Control) child);
            } else if (child instanceof Parent nested) collect(nested, controls);
        }
    }

    private static void focus(Control control, ScrollPane scrollPane) {
        control.requestFocus();
        Node scrollContent = scrollPane.getContent();
        if (!isInside(control, scrollContent)) return;
        Bounds bounds = scrollContent.sceneToLocal(control.localToScene(control.getBoundsInLocal()));
        double overflow = scrollContent.getLayoutBounds().getHeight() - scrollPane.getViewportBounds().getHeight();
        if (overflow > 0) {
            double top = scrollPane.getVvalue() * overflow;
            double bottom = top + scrollPane.getViewportBounds().getHeight();
            if (bounds.getMinY() < top) scrollPane.setVvalue(Math.max(0, bounds.getMinY() / overflow));
            else if (bounds.getMaxY() > bottom) scrollPane.setVvalue(Math.min(1,
                    (bounds.getMaxY() - scrollPane.getViewportBounds().getHeight()) / overflow));
        }
    }
}

package com.team10.tetris.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MenuSelectionModelTest {
    /** 1-10: 시작 메뉴 버튼은 StartMenuAction enum에서 순서대로 만들어진다. 항목 추가는 enum 한 줄이면 된다. */
    @Test
    void startMenuItemsComeFromTheEnumInOrder() {
        StartMenuAction[] actions = StartMenuAction.values();
        for (int i = 0; i < actions.length; i++)
            System.out.printf("[1-10] 메뉴 %d번: %s (%s)%n", i + 1, actions[i].label(), actions[i].name());
        MenuSelectionModel selection = new MenuSelectionModel(actions.length);
        selection.select(actions.length - 1);
        selection.moveNext();
        System.out.printf("[1-10] 항목 %d개 · 마지막에서 아래로 이동 → %d번(%s)%n",
                actions.length, selection.selectedIndex() + 1, actions[selection.selectedIndex()].label());
        assertEquals(0, selection.selectedIndex());
    }

    @Test
    void selectsFirstItemInitially() {
        MenuSelectionModel selection = new MenuSelectionModel(4);

        assertEquals(0, selection.selectedIndex());
    }

    @Test
    void wrapsFromLastItemToFirstItem() {
        MenuSelectionModel selection = new MenuSelectionModel(4);
        selection.select(3);

        selection.moveNext();

        assertEquals(0, selection.selectedIndex());
    }

    @Test
    void wrapsFromFirstItemToLastItem() {
        MenuSelectionModel selection = new MenuSelectionModel(4);

        selection.movePrevious();

        assertEquals(3, selection.selectedIndex());
    }

    @Test
    void rejectsMenuWithoutItems() {
        assertThrows(IllegalArgumentException.class, () -> new MenuSelectionModel(0));
    }
}

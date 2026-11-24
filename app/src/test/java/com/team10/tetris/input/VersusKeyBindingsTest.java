package com.team10.tetris.input;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.versus.PlayerSide;
import javafx.scene.input.KeyCode;
class VersusKeyBindingsTest {
    @TempDir Path dir;
    @Test void routesBothPlayersRejectsConflictsAndPersists() throws Exception {
        var keys=VersusKeyBindings.defaults();
        var input=new VersusKeyBindings.Input(PlayerSide.PLAYER1,GameCommand.LEFT);
        assertEquals(input,keys.inputFor(KeyCode.A).orElseThrow());
        assertEquals(PlayerSide.PLAYER2,keys.inputFor(KeyCode.ENTER).orElseThrow().player());
        assertThrows(IllegalArgumentException.class,()->keys.with(input,KeyCode.LEFT));
        assertThrows(IllegalArgumentException.class,()->keys.with(input,KeyCode.ESCAPE));
        Path file=dir.resolve("keys.properties"); keys.with(input,KeyCode.Z).save(file);
        assertEquals(KeyCode.Z,VersusKeyBindings.load(file).keyFor(input));
        java.nio.file.Files.writeString(file,"broken");
        assertEquals(KeyCode.A,VersusKeyBindings.load(file).keyFor(input));
    }
    @Test void holdHasItsOwnKeyPerPlayerAndOldFilesWithoutItStillLoad() throws Exception {
        var keys=VersusKeyBindings.defaults();
        var hold1=new VersusKeyBindings.Input(PlayerSide.PLAYER1,GameCommand.HOLD);
        var hold2=new VersusKeyBindings.Input(PlayerSide.PLAYER2,GameCommand.HOLD);
        assertEquals(hold1,keys.inputFor(KeyCode.Q).orElseThrow());
        assertEquals(hold2,keys.inputFor(KeyCode.SLASH).orElseThrow());
        assertEquals("보관",VersusKeyBindings.label(GameCommand.HOLD));
        assertTrue(keys.description(PlayerSide.PLAYER1).contains("보관 Q"));
        Path file=dir.resolve("old.properties");
        // 보관 키가 생기기 전에 저장한 파일: 왼쪽 키만 바꿔 둔 상태
        java.nio.file.Files.writeString(file,String.join("\n","PLAYER1.LEFT=Z","PLAYER1.RIGHT=D","PLAYER1.DOWN=S","PLAYER1.ROTATE=W","PLAYER1.HARD_DROP=SPACE",
                "PLAYER2.LEFT=LEFT","PLAYER2.RIGHT=RIGHT","PLAYER2.DOWN=DOWN","PLAYER2.ROTATE=UP","PLAYER2.HARD_DROP=ENTER"));
        var loaded=VersusKeyBindings.load(file);
        assertEquals(KeyCode.Z,loaded.keyFor(new VersusKeyBindings.Input(PlayerSide.PLAYER1,GameCommand.LEFT)));
        assertEquals(KeyCode.Q,loaded.keyFor(hold1));
    }
}

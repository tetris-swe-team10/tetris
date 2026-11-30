package com.team10.tetris.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.team10.tetris.chat.ChatFeed.Line;
import com.team10.tetris.chat.ChatSession.Entry;
import com.team10.tetris.chat.ChatSession.Result;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.util.Duration;

/**
 * 채팅 화면 조각: 최근 글 목록, 입력칸, 이모티콘 6개, 채팅 끄기. 스크롤 없이 칸에 온전히 들어가는 최근 글만 보여 준다.
 * 대기실용({@link #lobby})은 항상 입력칸이 있고, 게임용({@link #game})은 Enter로 입력칸을 열고 닫으며
 * 입력 중({@link #isTyping})에는 화면이 게임 조작 키를 막아야 한다. 글꼴·색은 {@code chat.css}.
 */
public final class ChatPanel extends Pane {
    /** 게임 화면에서는 이 시간이 지난 글을 목록에서 치운다(플레이를 가리지 않게). */
    static final long GAME_VISIBLE_MS = 15_000;
    private static final long STATUS_MS = 2_000;
    private static final double LINE_FONT = 13;

    private final ChatFeed session;
    private final boolean gameMode;
    private final Runnable returnFocus;
    private final Pane messages = new Pane();
    private final TextField input = new TextField();
    private final Button send = new Button("보내기");
    private final Label hint = new Label();
    private final ToggleButton mute = new ToggleButton("채팅 끄기");
    private final List<Button> emojiButtons = new ArrayList<>();
    private final double messageWidth, messageHeight;
    private final Runnable updater = this::render;
    private final Timeline refresh = new Timeline(new KeyFrame(Duration.millis(500), event -> render()));
    private String status = "";
    private long statusUntilMs;
    private boolean open;
    private boolean showKeyHints = true;

    private ChatPanel(ChatFeed session, boolean gameMode, Runnable returnFocus, double width, double height,
            double messageWidth, double messageHeight) {
        this.session = Objects.requireNonNull(session);
        this.gameMode = gameMode;
        this.returnFocus = Objects.requireNonNull(returnFocus);
        this.messageWidth = messageWidth;
        this.messageHeight = messageHeight;
        getStyleClass().add("chat-panel");
        getStylesheets().add(Objects.requireNonNull(ChatPanel.class.getResource("/com/team10/tetris/chat.css")).toExternalForm());
        setMinSize(width, height);
        setPrefSize(width, height);
        setMaxSize(width, height);
        messages.setMouseTransparent(true);
        messages.setMinSize(messageWidth, messageHeight);
        messages.setPrefSize(messageWidth, messageHeight);
        place(messages, 10, 4, messageWidth, messageHeight);

        input.getStyleClass().add("chat-input");
        input.setPromptText("메시지 입력 (" + ChatSession.MAX_TEXT + "자까지)");
        input.getProperties().put("chat", Boolean.TRUE);
        input.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().length() > ChatSession.MAX_TEXT ? null : change));
        input.setOnAction(event -> submit());
        send.getStyleClass().add("chat-send");
        send.setFocusTraversable(false);
        send.setOnAction(event -> submit());
        hint.getStyleClass().add("chat-hint");
        mute.getStyleClass().add("chat-mute");
        mute.setFocusTraversable(false);
        mute.setSelected(session.isMuted());
        mute.setOnAction(event -> {
            session.setMuted(mute.isSelected());
            returnFocus.run();
        });
        if (gameMode) {
            // 게임 중에는 안내 글을 눌러도 입력칸이 열린다(Enter를 몰라도 보낼 수 있게).
            hint.setCursor(javafx.scene.Cursor.HAND);
            hint.setOnMouseClicked(event -> { if (!open) open(); else if (!showKeyHints) close(); });
        }
        getChildren().addAll(messages, input, send, hint, mute);
        for (ChatEmoji emoji : ChatEmoji.values()) {
            Button button = new Button(emoji.glyph());
            button.getStyleClass().add("chat-emoji");
            button.setFocusTraversable(false);
            button.setAccessibleText(emoji.label());
            button.setUserData(emoji);
            button.setOnAction(event -> {
                report(session.sendEmoji(emoji));
                returnFocus.run();
            });
            emojiButtons.add(button);
            getChildren().add(button);
        }
        // 화면에 붙어 있는 동안만 갱신 알림을 받는다. 게임 화면은 재대전마다 새로 만들어지므로 떨어질 때 지우지 않으면 지난 패널이 쌓인다.
        sceneProperty().addListener((observable, old, scene) -> {
            if (scene == null) {
                refresh.stop();
                session.removeOnUpdate(updater);
            } else {
                session.addOnUpdate(updater);
                render();
                refresh.play();
            }
        });
        refresh.setCycleCount(Animation.INDEFINITE);
    }

    /** 대기실용: 848×104 띠. */
    public static ChatPanel lobby(ChatFeed session, Runnable returnFocus) {
        ChatPanel panel = new ChatPanel(session, false, returnFocus, 848, 104, 560, 66);
        place(panel.input, 10, 74, 466, 24);
        place(panel.send, 484, 74, 84, 24);
        place(panel.hint, 590, 6, 240, 18);
        place(panel.mute, 744, 6, 94, 22);
        panel.hint.setLayoutX(590);
        panel.placeEmojis(590, 38, 40, 38, 30);
        panel.render();
        return panel;
    }

    /** 세로 화면 대기실용: 592×128 판. 글 3줄, 입력칸, 이모티콘 줄, 안내 글을 위아래로 쌓는다. */
    public static ChatPanel lobbyPortrait(ChatFeed session, Runnable returnFocus) {
        ChatPanel panel = new ChatPanel(session, false, returnFocus, 592, 128, 572, 56);
        place(panel.input, 10, 62, 420, 24);
        place(panel.send, 436, 62, 70, 24);
        place(panel.mute, 512, 61, 70, 26);
        panel.placeEmojis(10, 94, 40, 38, 28);
        place(panel.hint, 262, 98, 320, 20);
        panel.render();
        return panel;
    }

    /** 게임용: 520×126. 입력칸은 {@link #open}으로 열 때만 보인다. */
    public static ChatPanel game(ChatFeed session, Runnable returnFocus) {
        ChatPanel panel = new ChatPanel(session, true, returnFocus, 520, 126, 500, 51);
        place(panel.input, 10, 58, 410, 24);
        place(panel.send, 426, 58, 84, 24);
        place(panel.hint, 10, 90, 300, 30);
        panel.placeEmojis(316, 90, 33, 31, 28);
        place(panel.mute, 10, 90, 94, 28);
        panel.hint.setLayoutX(112);
        place(panel.hint, 112, 94, 196, 22);
        panel.render();
        return panel;
    }

    /** 게임용 좁은 판(다인 대전): 304×126. 글은 2줄, 입력칸은 {@link #open}으로 열 때만 보인다. */
    public static ChatPanel compact(ChatFeed session, Runnable returnFocus) {
        ChatPanel panel = new ChatPanel(session, true, returnFocus, 304, 126, 284, 44);
        place(panel.input, 10, 52, 200, 24);
        place(panel.send, 214, 52, 80, 24);
        place(panel.mute, 10, 82, 88, 26);
        panel.placeEmojis(102, 82, 33, 31, 26);
        place(panel.hint, 10, 106, 284, 18);
        panel.render();
        return panel;
    }

    private void placeEmojis(double x, double y, double step, double width, double height) {
        for (int i = 0; i < emojiButtons.size(); i++) place(emojiButtons.get(i), x + i * step, y, width, height);
    }

    private static <T extends javafx.scene.layout.Region> T place(T node, double x, double y, double width, double height) {
        node.setMinSize(width, height);
        node.setPrefSize(width, height);
        node.setMaxSize(width, height);
        node.relocate(x, y);
        return node;
    }

    // ---- 입력 ----

    /** 게임용: 입력칸을 열고 입력을 시작한다. */
    public void open() {
        if (!gameMode || open) return;
        open = true;
        render();
        input.requestFocus();
    }

    /** 게임용: 입력칸을 닫고 게임 화면으로 포커스를 돌려준다. 쓰던 글은 지운다. */
    public void close() {
        if (!gameMode || !open) return;
        open = false;
        input.clear();
        render();
        returnFocus.run();
    }

    /** 입력칸에 포커스를 둔다(대기실 T 키). */
    public void focusInput() {
        if (!gameMode || open) input.requestFocus();
        else open();
    }

    public boolean isOpen() { return open; }

    /** 글자를 입력 중인가. 그동안 게임·대기실 단축키는 동작하지 않아야 한다. */
    public boolean isTyping() {
        // 창이 비활성이어도(예: macOS 테스트) 입력칸이 포커스 대상이면 입력 중으로 본다.
        return input.isFocused() || (input.getScene() != null && input.getScene().getFocusOwner() == input);
    }

    /** 입력칸 내용을 보낸다. 보내면 비우고, 게임용은 입력칸도 닫는다. */
    public void submit() {
        Result result = session.sendText(input.getText());
        report(result);
        if (result == Result.SENT) {
            input.clear();
            if (gameMode) close();
        } else if (result == Result.EMPTY && gameMode) {
            close();
        }
    }

    /** F1~F6 같은 단축키로 이모티콘 n(0~5)을 보낸다. */
    public void sendEmoji(int index) {
        if (index < 0 || index >= ChatEmoji.values().length) return;
        report(session.sendEmoji(ChatEmoji.values()[index]));
    }

    /** 키 이벤트를 채팅이 쓰는지: F1~F6이면 이모티콘 번호, 아니면 -1. */
    public static int emojiIndexOf(KeyCode code) {
        return switch (code) {
            case F1 -> 0;
            case F2 -> 1;
            case F3 -> 2;
            case F4 -> 3;
            case F5 -> 4;
            case F6 -> 5;
            default -> -1;
        };
    }

    private void report(Result result) {
        String message = switch (result) {
            case SENT, EMPTY -> "";
            case TOO_FAST -> "1초에 한 번만 보낼 수 있어요";
            case TOO_LONG -> ChatSession.MAX_TEXT + "자까지 보낼 수 있어요";
            case DISCONNECTED -> "연결이 끊겨 보낼 수 없어요";
        };
        status = message;
        statusUntilMs = session.nowMs() + STATUS_MS;
        render();
    }

    public void hideKeyHints() {
        showKeyHints = false;
        render();
    }

    // ---- 그리기 ----

    /** 현재 기록·상태로 다시 그린다. */
    public void render() {
        mute.setSelected(session.isMuted());
        mute.setText(session.isMuted() ? "채팅 켜기" : "채팅 끄기");
        boolean typing = !gameMode || open;
        input.setVisible(typing);
        send.setVisible(typing);
        boolean statusShown = !status.isEmpty() && session.nowMs() < statusUntilMs;
        hint.getStyleClass().remove("chat-hint-error");
        if (statusShown) hint.getStyleClass().add("chat-hint-error");
        if (statusShown) hint.setText(status);
        else if (session.isMuted()) hint.setText("채팅 끄는 중 · 상대 글이 안 보여요");
        else if (!showKeyHints) hint.setText(gameMode ? (open ? "채팅 닫기" : "채팅 열기") : "");
        else hint.setText(gameMode ? (open ? "Enter 보내기 · Esc 닫기" : "Enter 채팅 · F1~F6 이모티콘")
                : "이모티콘 (F1~F6) · T 입력");
        messages.getChildren().setAll(visibleLines());
    }

    private List<Node> visibleLines() {
        List<Line> entries = session.lines();
        long now = session.nowMs();
        boolean muted = session.isMuted();
        List<Node> lines = new ArrayList<>();
        double used = 0;
        for (int i = entries.size() - 1; i >= 0; i--) {
            Line entry = entries.get(i);
            if (muted && !entry.mine()) continue; // 채팅을 끄면 이미 와 있던 상대 글도 숨긴다(켜면 다시 보인다)
            if (gameMode && now - entry.atMs() > GAME_VISIBLE_MS) break;
            String text = describe(entry);
            double height = measure(text);
            if (used + height > messageHeight) break;
            Label line = new Label(text);
            line.getStyleClass().addAll("chat-line", entry.mine() ? "chat-mine" : "chat-theirs");
            line.setWrapText(true);
            line.setPrefWidth(messageWidth);
            line.setMinHeight(height);
            line.setMaxHeight(height);
            lines.add(0, line);
            used += height;
        }
        double y = messageHeight - used;
        for (Node line : lines) {
            line.relocate(0, y);
            y += ((Label) line).getMinHeight();
        }
        return lines;
    }

    static String describe(Line line) {
        return line.isEmoji() ? line.who() + " : " + line.emoji().glyph() : line.who() + " : " + line.text();
    }

    static String describe(Entry entry, String myName, String peerName) {
        String who = entry.mine() ? myName : peerName;
        return entry.isEmoji() ? who + " : " + entry.emoji().glyph() : who + " : " + entry.text();
    }

    /** 글이 칸 너비에서 줄바꿈되었을 때의 높이. */
    private double measure(String text) {
        Text probe = new Text(text);
        probe.setFont(Font.font("Noto Sans KR", LINE_FONT));
        probe.setWrappingWidth(messageWidth);
        return Math.ceil(probe.getLayoutBounds().getHeight()) + 2;
    }

    // ---- 테스트용 ----

    public TextField inputField() { return input; }
    public List<Button> emojiButtons() { return emojiButtons; }
    public ToggleButton muteButton() { return mute; }
    public Pane messageArea() { return messages; }
    public Label hintLabel() { return hint; }
    public Button sendButton() { return send; }
}

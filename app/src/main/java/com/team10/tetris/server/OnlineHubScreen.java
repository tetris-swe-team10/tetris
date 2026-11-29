package com.team10.tetris.server;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.*;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.multi.MultiGameView;
import com.team10.tetris.net.*;
import com.team10.tetris.profile.*;
import com.team10.tetris.server.OnlineProtocol.*;
import com.team10.tetris.ui.*;

/** 전용 서버 연결·방 코드·준비/재대전의 기능 진입점. 상점/채팅/V13 시안은 Claude 화면과 별도다. */
public final class OnlineHubScreen extends BorderPane {
    private final TextField host = new TextField("127.0.0.1"), port = new TextField("52012"), nickname = new TextField("Guest");
    private final TextField code = new TextField(), title = new TextField("새 방");
    private final CheckBox tls = new CheckBox("TLS");
    private final ComboBox<Mode> mode = new ComboBox<>();
    private final ComboBox<VersusRule> rule = new ComboBox<>();
    private final ListView<RoomInfo> rooms = new ListView<>();
    private final Label notice = new Label(), account = new Label(), roster = new Label();
    private final VBox roomControls = new VBox(10);
    private final Consumer<Parent> show;
    private final GameKeyBindings keys;
    private final boolean colorBlind;
    private final GuestCredentials credentials;
    private final ProfileStore profiles;
    private OnlineProfileSync profileSync;
    private OnlineClient client;
    private RoomState roomState;
    private String serverKey;
    private boolean gameShown;

    public OnlineHubScreen(Consumer<Parent> show, Runnable back, GameKeyBindings keys, boolean colorBlind) {
        this(show, back, keys, colorBlind, new GuestCredentials(Path.of(System.getProperty("user.home"),
                ".team10-tetris", "online-credentials.properties")));
    }
    public OnlineHubScreen(Consumer<Parent> show, Runnable back, GameKeyBindings keys, boolean colorBlind, ProfileStore profiles) {
        this(show, back, keys, colorBlind, new GuestCredentials(Path.of(System.getProperty("user.home"),
                ".team10-tetris", "online-credentials.properties")), profiles);
    }
    public OnlineHubScreen(Consumer<Parent> show, Runnable back, GameKeyBindings keys, boolean colorBlind, GuestCredentials credentials) {
        this(show, back, keys, colorBlind, credentials, new LocalProfileStore(Path.of(System.getProperty("user.home"),
                ".team10-tetris", "profile.properties")));
    }
    public OnlineHubScreen(Consumer<Parent> show, Runnable back, GameKeyBindings keys, boolean colorBlind,
            GuestCredentials credentials, ProfileStore profiles) {
        this.show = show; this.keys = keys; this.colorBlind = colorBlind; this.credentials = credentials; this.profiles = profiles;
        nickname.setText(profiles.load().nickname());
        setId("online-hub"); AppFonts.apply(this);
        host.setId("online-host"); port.setId("online-port"); nickname.setId("online-nickname");
        code.setId("online-room-code"); mode.setId("online-room-mode"); account.setId("online-account");
        roster.setId("online-roster");
        notice.setId("online-notice");
        getStylesheets().add(java.util.Objects.requireNonNull(getClass().getResource("/com/team10/tetris/online-server.css")).toExternalForm());
        getStyleClass().add("online-hub"); setPadding(new Insets(24));
        host.setPromptText("서버 주소"); host.setPrefColumnCount(15); port.setPrefColumnCount(5);
        nickname.setPromptText("닉네임"); nickname.setPrefColumnCount(8);
        FlowPane connection = new FlowPane(8, 8, new Label("전용 서버"), host, port, tls, nickname,
                button("접속", this::connect), button("연결 종료", this::disconnect), button("이전 화면", () -> { disconnect(); back.run(); }));
        setTop(new VBox(10, connection, account, notice));
        mode.getItems().setAll(Mode.values()); mode.setValue(Mode.FRIENDLY);
        mode.setConverter(new javafx.util.StringConverter<>() {
            public String toString(Mode value) { return value == Mode.RANKED ? "경쟁전 · MMR" : "친선전"; }
            public Mode fromString(String value) { throw new UnsupportedOperationException(); }
        });
        rule.getItems().setAll(VersusRule.values()); rule.setValue(VersusRule.NORMAL);
        mode.valueProperty().addListener((o, before, selected) -> {
            rule.setDisable(selected == Mode.RANKED);
            if (selected == Mode.RANKED) rule.setValue(VersusRule.NORMAL);
        });
        rooms.setCellFactory(list -> new ListCell<>() {
            protected void updateItem(RoomInfo value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? "" : value.code() + " · " + value.title() + " · "
                        + (value.mode() == Mode.RANKED ? "경쟁전" : "친선전") + " · " + value.players() + "/" + value.capacity()
                        + (value.inGame() ? " · 진행 중" : ""));
            }
        });
        rooms.getSelectionModel().selectedItemProperty().addListener((o, before, selected) -> { if (selected != null) code.setText(selected.code()); });
        code.setPromptText("방 코드 6자리"); code.setPrefColumnCount(8);
        VBox lobby = new VBox(12,
                new FlowPane(8, 8, button("방 목록 새로고침", () -> send(new ListRooms())),
                        button("전체 랭킹", () -> send(new Leaderboard(50)))),
                rooms,
                new FlowPane(8, 8, code, button("코드로 입장", () -> send(new JoinRoom(code.getText())))),
                new FlowPane(8, 8, title, mode, rule, button("방 만들기", () -> send(new CreateRoom(title.getText(), mode.getValue(),
                        VersusConfig.of(mode.getValue() == Mode.RANKED ? VersusRule.NORMAL : rule.getValue(), Difficulty.NORMAL))))),
                roster, roomControls);
        VBox.setVgrow(rooms, Priority.ALWAYS); setCenter(lobby); BorderPane.setMargin(lobby, new Insets(16, 0, 0, 0));
        roomControls.getChildren().add(new FlowPane(8, 8, button("준비", () -> send(new Ready(true))),
                button("준비 취소", () -> send(new Ready(false))), button("시작", () -> send(new Start())),
                button("재대전 동의", () -> send(new Rematch(true))), button("재대전 취소", () -> send(new Rematch(false))),
                button("방 나가기", () -> send(new LeaveRoom()))));
        roomControls.setDisable(true); notice.setWrapText(true); roster.setWrapText(true);
    }
    private Button button(String text, Runnable action) {
        Button button = new Button(text); button.setOnAction(event -> action.run()); return button;
    }
    private void connect() {
        try {
            OnlineClient previous = client; client = null;
            if (previous != null) previous.close();
            String address = host.getText().strip(); int serverPort = Integer.parseInt(port.getText().strip());
            serverKey = address + ":" + serverPort + ":" + tls.isSelected();
            var nextSync = new OnlineProfileSync(profiles, credentials);
            NetMessage authentication = nextSync.authentication(serverKey, nickname.getText());
            client = OnlineClient.connect(address, serverPort, tls.isSelected(), Platform::runLater);
            profileSync = nextSync;
            gameShown = false; roomState = null; roomControls.setDisable(true);
            listen(); notice.setText("접속 중…");
            client.send(authentication);
        } catch (IOException | IllegalArgumentException failure) { notice.setText("접속 정보를 확인해 주세요: " + failure.getMessage()); }
    }
    private void listen() {
        OnlineClient active = client;
        active.onMessage(message -> { if (client == active) receive(message); });
        active.onStateChanged(state -> { if (client == active && state == ConnectionState.DISCONNECTED) notice.setText("서버 연결이 종료됐습니다."); });
    }
    private void receive(NetMessage message) {
        if (message instanceof Registered registered) {
            displayAccount(registered.account());
            try { profileSync.registered(registered); notice.setText("연결되었습니다."); }
            catch (IOException | SecurityException failure) { notice.setText("프로필 저장/확인 실패: " + failure.getMessage()); }
            send(new ListRooms());
        } else if (message instanceof Profile profile) { updateAccount(profile.account()); send(new ListRooms()); }
        else if (message instanceof Rooms list) rooms.getItems().setAll(list.rooms());
        else if (message instanceof OnlineProtocol.Error error) notice.setText(error.message());
        else if (message instanceof LeftRoom) {
            roomState = null; roomControls.setDisable(true); roster.setText(""); send(new ListRooms());
        } else if (message instanceof Ranking ranking) {
            StringBuilder text = new StringBuilder();
            for (Rank row : ranking.rows()) text.append(row.position()).append("  ").append(row.nickname()).append("  ")
                    .append(row.rating()).append(" MMR  ").append(row.games()).append("전\n");
            Alert alert = new Alert(Alert.AlertType.INFORMATION, text.isEmpty() ? "아직 경쟁전 기록이 없습니다." : text.toString());
            AppFonts.apply(alert.getDialogPane()); alert.setHeaderText("전체 랭킹"); alert.show();
        } else if (message instanceof RoomState state) {
            roomState = state; roomControls.setDisable(false);
            code.setText(state.room().code());
            roster.setText("방 코드 " + state.room().code() + " · " + state.players().stream()
                    .map(p -> p.name() + (p.host() ? " (방장)" : p.ready() ? " (준비)" : "")).collect(java.util.stream.Collectors.joining(" / "))
                    + " · 재대전 동의 " + state.rematchVotes().size() + "/" + state.players().size());
            if (state.room().inGame() && state.boards().containsKey(state.myId()) && !gameShown) showGame(state);
        }
    }
    private void showGame(RoomState state) {
        gameShown = true;
        var model = new OnlineGameModel(client, state, this::updateAccount);
        CanvasBoardRenderer renderer = new CanvasBoardRenderer(); renderer.setPalette(BlockPalette.of(colorBlind));
        var game = new MultiGameView(model, renderer, keys, () -> {
            gameShown = false; listen(); show.accept(this); receive(model.state()); send(new Rematch(true));
        }, () -> { disconnect(); show.accept(this); }, "▶ 재대전 동의");
        show.accept(game);
    }
    private void updateAccount(Account value) {
        displayAccount(value);
        try { profileSync.update(value); notice.setText("연결되었습니다."); }
        catch (IOException | SecurityException failure) { notice.setText("프로필 저장/확인 실패: " + failure.getMessage()); }
    }
    private void displayAccount(Account value) {
        account.setText(value.profile().nickname() + " · " + value.rating() + " MMR · " + value.coins() + " 코인");
    }
    private void send(NetMessage message) { if (client == null) notice.setText("서버에 먼저 접속해 주세요."); else client.send(message); }
    private void disconnect() {
        OnlineClient previous = client; client = null;
        if (previous != null) previous.close();
        gameShown = false; roomState = null; rooms.getItems().clear(); roomControls.setDisable(true);
        roster.setText(""); account.setText(""); notice.setText("연결 종료");
    }
}

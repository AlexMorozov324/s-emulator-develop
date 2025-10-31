package ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import ui.http.ApiClient;
import ui.session.Session;

public class MainApp extends Application {


    public static final String BASE_URL = "http://localhost:8080/server";

    @Override
    public void start(Stage stage) throws Exception {
        String currentUser = "sasha";

        ApiClient.init(BASE_URL);

        Session.getInstance().clear();

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/ui/login.fxml"));
        Scene scene = new Scene(loader.load(), 1200, 800);
        stage.setTitle("S-Emulator – Login");
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}

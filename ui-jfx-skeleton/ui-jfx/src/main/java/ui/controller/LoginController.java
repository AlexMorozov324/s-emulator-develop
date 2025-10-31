package ui.controller;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import ui.session.Session;

public class LoginController {

    @FXML private TextField txtUser;

    @FXML
    private void onLogin(ActionEvent e) {
        try {
            String user = (txtUser != null && txtUser.getText() != null) ? txtUser.getText().trim() : "";
            if (user.isEmpty()) {
                Alert a = new Alert(Alert.AlertType.WARNING, "Please enter a username.");
                a.setHeaderText(null);
                a.showAndWait();
                return;
            }

            // save locally and go to DASHBOARD (not Execution)
            Session.getInstance().setUsername(user);

            Stage stage = (Stage) txtUser.getScene().getWindow();
            Parent root = FXMLLoader.load(getClass().getResource("/ui/dashboard.fxml"));
            stage.setScene(new Scene(root, 1200, 800));
            stage.setTitle("S-Emulator – Dashboard (" + user + ")");
            stage.show();

        } catch (Exception ex) {
            Alert a = new Alert(Alert.AlertType.ERROR, ex.getMessage());
            a.setHeaderText("Login failed");
            a.showAndWait();
        }
    }
}

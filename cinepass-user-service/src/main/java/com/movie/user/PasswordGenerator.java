
package com.movie.user;

import javax.swing.JOptionPane;
import javax.swing.JPasswordField;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public class PasswordGenerator {

    public static void main(String[] args) {

        JPasswordField passwordField = new JPasswordField();

        int result = JOptionPane.showConfirmDialog(
                null,
                passwordField,
                "Enter new admin password",
                JOptionPane.OK_CANCEL_OPTION
        );

        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        String password = new String(passwordField.getPassword());

        if (password.isBlank()) {
            System.out.println("Password cannot be empty.");
            return;
        }

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        String hash = encoder.encode(password);

        System.out.println("Generated BCrypt Hash:");
        System.out.println(hash);
    }
}

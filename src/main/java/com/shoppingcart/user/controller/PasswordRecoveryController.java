package com.shoppingcart.user.controller;

import com.shoppingcart.user.service.password.PasswordRecoverService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import static com.shoppingcart.user.util.AppUtil.validPassword;

@Controller
@RequiredArgsConstructor
public class PasswordRecoveryController {
    private final PasswordRecoverService recovery;

    @GetMapping("/reset-password/{uuid}")
    public String form(@PathVariable String uuid, Model model, HttpServletResponse response) {
        if (!recovery.tokenIsValid(uuid)) return expired(response);
        model.addAttribute("uuid", uuid);
        return "reset-password";
    }

    @PostMapping("/reset-password/{uuid}")
    public String reset(@PathVariable String uuid, @RequestParam String password, @RequestParam String confirmPassword,
                        Model model, HttpServletResponse response) {
        if (!validPassword(password) || !password.equals(confirmPassword)) {
            model.addAttribute("error", "Revisa la longitud y confirma que las dos contraseñas coinciden.");
            response.setStatus(400);
            return form(uuid, model, response);
        }
        return recovery.changePassword(uuid, password, confirmPassword) ? "password-changed" : expired(response);
    }

    private String expired(HttpServletResponse response) {
        response.setStatus(410);
        return "error-page";
    }
}

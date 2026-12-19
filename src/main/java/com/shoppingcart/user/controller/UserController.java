package com.shoppingcart.user.controller;

import java.util.List;
import java.util.Optional;
import com.shoppingcart.user.api.*;
import com.shoppingcart.user.dto.*;
import com.shoppingcart.user.service.password.PasswordRecoverService;
import com.shoppingcart.user.service.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.NativeWebRequest;

@RestController
@RequestMapping("/v1/user")
@RequiredArgsConstructor
public class UserController implements LoginApi, SignUpApi, RecoveryPasswordApi, DefaultApi {
    private final UserService userService;
    private final PasswordRecoverService recovery;

    @Override public Optional<NativeWebRequest> getRequest() {
        return LoginApi.super.getRequest();
    }

    @Override public ResponseEntity<Void> recoverPassword(RecoveryPasswordRequest request) {
        recovery.recoverPassword(request.getEmail());
        return ResponseEntity.ok().build();
    }

    @Override public ResponseEntity<JwtResponse> login(LoginRequest request) {
        return ResponseEntity.ok(userService.login(request));
    }

    @Override public ResponseEntity<JwtResponse> signUp(SignUpRequest request) {
        return ResponseEntity.ok(userService.signUp(request));
    }

    @Override public ResponseEntity<List<UserResponse>> getAllUsers() {
        return ResponseEntity.ok(userService.getAllUsers());
    }
}

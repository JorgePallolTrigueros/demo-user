package com.shoppingcart.user.service.user;

import com.shoppingcart.user.dto.*;

import java.util.List;

public interface UserService {

    JwtResponse login(LoginRequest loginRequest);

    JwtResponse signUp(SignUpRequest signUpRequest);

    List<UserResponse> getAllUsers();
}

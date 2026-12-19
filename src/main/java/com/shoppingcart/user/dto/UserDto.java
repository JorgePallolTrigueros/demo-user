package com.shoppingcart.user.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserDto(String email, String name, String token) {
    @Override public String toString() { return "UserDto [datos privados]"; }
}

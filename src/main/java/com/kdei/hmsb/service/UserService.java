package com.kdei.hmsb.service;

import com.kdei.hmsb.dto.LoginRequest;
import com.kdei.hmsb.dto.RegistrationRequest;
import com.kdei.hmsb.model.User;

public interface UserService {
    User register(RegistrationRequest req);
    String authenticate(LoginRequest req);
    void changePassword(String email, com.kdei.hmsb.dto.ChangePasswordRequest request);
}

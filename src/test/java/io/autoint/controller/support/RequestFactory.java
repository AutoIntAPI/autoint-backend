package io.autoint.controller.support;

import io.autoint.model.dto.request.CreateOrganizationRequest;
import io.autoint.model.dto.request.DeleteOrganizationRequest;
import io.autoint.model.dto.request.LoginRequest;
import io.autoint.model.dto.request.RefreshTokenRequest;
import io.autoint.model.dto.request.RegisterRequest;
import io.autoint.model.dto.request.UpdateOrganizationRequest;

public final class RequestFactory {

    private RequestFactory() {
    }

    public static RegisterRequest validRegisterRequest() {
        return RegisterRequest.builder()
            .email("tester@test.com")
            .password("password")
            .build();
    }

    public static LoginRequest validLoginRequest() {
        return new LoginRequest("tester@test.com", "password");
    }

    public static RefreshTokenRequest validRefreshTokenRequest() {
        return new RefreshTokenRequest("refresh-token");
    }

    public static CreateOrganizationRequest validCreateOrganizationRequest() {
        return CreateOrganizationRequest.builder()
            .name("Acme Org")
            .description("Desc")
            .build();
    }

    public static UpdateOrganizationRequest validUpdateOrganizationRequest() {
        return UpdateOrganizationRequest.builder()
            .name("Updated Org")
            .description("Updated")
            .build();
    }

    public static DeleteOrganizationRequest validDeleteOrganizationRequest() {
        return DeleteOrganizationRequest.builder()
            .confirmOrganizationName("Acme Org")
            .reason("No longer needed")
            .build();
    }
}

package io.autoint.api;

public final class ApiRequestContext {

    public static final String REQUEST_ID_ATTRIBUTE = ApiRequestContext.class.getName() + ".requestId";
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    private ApiRequestContext() {
    }
}

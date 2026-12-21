package railway.web.dto;

/**
 * Standard API response wrapper for consistent JSON formatting.
 */
public class ApiResponse<T> {
    private boolean success;
    private String message;
    private T data;

    public ApiResponse() {
    }

    public ApiResponse(boolean success, String message, T data) {
        this.success = success;
        this.message = message;
        this.data = data;
    }

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(true, message, data);
    }

    /**
     * Convenience factory for a successful response with a default {@code "OK"} message.
     */
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, "OK", data);
    }

    public static <T> ApiResponse<T> error(String message) {
        return new ApiResponse<>(false, message, null);
    }

    /**
     * Convenience factory for an error response carrying optional diagnostic payload data.
     */
    public static <T> ApiResponse<T> error(String message, T data) {
        return new ApiResponse<>(false, message, data);
    }

    /**
     * Returns true when this response carries a non-null payload.
     */
    public boolean hasData() {
        return data != null;
    }

    /**
     * Returns true when this response contains a non-blank status or error message.
     */
    public boolean hasMessage() {
        return message != null && !message.trim().isEmpty();
    }

    /**
     * Returns true when this response represents an error ({@code !success}).
     */
    public boolean isError() {
        return !success;
    }

    /**
     * Returns the trimmed message string, or an empty string if {@code message} is null.
     */
    public String getSafeMessage() {
        return message != null ? message.trim() : "";
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }
}

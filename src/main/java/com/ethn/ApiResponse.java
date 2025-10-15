package com.ethn;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.HashMap;
import java.util.Map;

/**
 * Standard API response wrapper for consistent JSON responses across all
 * endpoints
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse {
  private String message;
  private String error;
  private Map<String, Object> data;

  public ApiResponse() {
  }

  private ApiResponse(String message, String error, Map<String, Object> data) {
    this.message = message;
    this.error = error;
    this.data = data;
  }

  /**
   * Creates a success response with a message
   */
  public static ApiResponse success(String message) {
    return new ApiResponse(message, null, null);
  }

  /**
   * Creates a success response with data
   */
  public static ApiResponse successWithData(Map<String, Object> data) {
    return new ApiResponse(null, null, data);
  }

  /**
   * Creates a success response with message and data
   */
  public static ApiResponse success(String message, Map<String, Object> data) {
    return new ApiResponse(message, null, data);
  }

  /**
   * Creates an error response
   */
  public static ApiResponse error(String error) {
    return new ApiResponse(null, error, null);
  }

  /**
   * Creates a simple key-value map response (for backward compatibility)
   */
  public static Map<String, String> simpleResponse(String key, String value) {
    Map<String, String> response = new HashMap<>();
    response.put(key, value);
    return response;
  }

  /**
   * Creates a simple success message response
   */
  public static Map<String, String> simpleSuccess(String message) {
    return simpleResponse("Message", message);
  }

  /**
   * Creates a simple error message response
   */
  public static Map<String, String> simpleError(String error) {
    return simpleResponse("Error", error);
  }

  // Getters and setters
  public String getMessage() {
    return message;
  }

  public void setMessage(String message) {
    this.message = message;
  }

  public String getError() {
    return error;
  }

  public void setError(String error) {
    this.error = error;
  }

  public Map<String, Object> getData() {
    return data;
  }

  public void setData(Map<String, Object> data) {
    this.data = data;
  }
}

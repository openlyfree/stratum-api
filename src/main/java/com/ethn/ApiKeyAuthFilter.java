package com.ethn;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

/**
 * Global API Key authentication filter for all REST endpoints.
 * Reads the API key from the password.txt file in the Stratum directory.
 */
@Provider
public class ApiKeyAuthFilter implements ContainerRequestFilter {

  private static final Logger LOG = Logger.getLogger(ApiKeyAuthFilter.class);
  private static final String API_KEY_HEADER = "Key";
  private static final String DEFAULT_API_KEY = "adminaccesskey789";
  private static final String PASSWORD_FILE = "Stratum" + File.separator + "password.txt";

  private String validApiKey;

  public ApiKeyAuthFilter() {
    this.validApiKey = loadApiKeyFromFile();
  }

  /**
   * Loads the API key from the password.txt file
   * 
   * @return The API key or the default if file cannot be read
   */
  private String loadApiKeyFromFile() {
    String workingDir = System.getProperty("user.dir");
    String passwordFilePath = workingDir + File.separator + PASSWORD_FILE;
    File passwordFile = new File(passwordFilePath);

    if (!passwordFile.exists()) {
      LOG.warn("Password file not found at " + passwordFilePath + ", using default API key");
      return DEFAULT_API_KEY;
    }

    try (BufferedReader reader = new BufferedReader(new FileReader(passwordFile))) {
      String apiKey = reader.readLine();
      if (apiKey != null && !apiKey.trim().isEmpty()) {
        LOG.info("API key loaded successfully from password.txt");
        return apiKey.trim();
      } else {
        LOG.warn("Password file is empty, using default API key");
        return DEFAULT_API_KEY;
      }
    } catch (IOException e) {
      LOG.error("Failed to read password file: " + e.getMessage() + ", using default API key");
      return DEFAULT_API_KEY;
    }
  }

  @Override
  public void filter(ContainerRequestContext requestContext) {
    // Get the API key from the request header
    String apiKey = requestContext.getHeaderString(API_KEY_HEADER);

    // Check if the API key is missing
    if (apiKey == null || apiKey.trim().isEmpty()) {
      requestContext.abortWith(Response.status(Response.Status.UNAUTHORIZED)
          .entity("{\"error\": \"Missing API Key. Include 'Key' header in your request\"}")
          .build());
      return;
    }

    // Check if the API key is incorrect
    if (!apiKey.equals(validApiKey)) {
      LOG.warn("Invalid API key attempt: " + apiKey.substring(0, Math.min(4, apiKey.length())) + "...");
      requestContext.abortWith(Response.status(Response.Status.UNAUTHORIZED)
          .entity("{\"error\": \"Invalid API Key\"}")
          .build());
    }

    // If the API key is valid, the filter finishes, and the request proceeds to the
    // endpoint
  }
}

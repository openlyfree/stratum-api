package com.ethn;

import io.quarkus.runtime.Quarkus;
import io.quarkus.runtime.annotations.QuarkusMain;
import org.jboss.logging.Logger;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Main entry point for the Stratum server management application.
 * Initializes configuration files and starts the Quarkus runtime.
 */
@QuarkusMain
public class Main {

  private static final Logger LOG = Logger.getLogger(Main.class);

  // Configuration constants
  private static final String STRATUM_DIR = "Stratum";
  private static final String SERVERS_DIR = "Servers";
  private static final String BROWSER_CONFIG_FILE = "browser.txt";
  private static final String PASSWORD_FILE = "password.txt";
  private static final String DEFAULT_BROWSER = "c"; // Chrome
  private static final String DEFAULT_PASSWORD = "adminaccesskey789";

  public static void main(String[] args) {
    LOG.info("Starting Stratum Server Management API...");

    try {
      // Initialize directory structure
      initializeDirectories();

      // Initialize configuration files
      String browser = (args.length > 0 && args[0] != null) ? args[0] : DEFAULT_BROWSER;
      String password = (args.length > 1 && args[1] != null) ? args[1] : DEFAULT_PASSWORD;

      initializeBrowserConfig(browser);
      initializePasswordFile(password);

      LOG.info("Stratum initialization completed successfully");

    } catch (Exception e) {
      LOG.error("Failed to initialize Stratum", e);
      System.err.println("FATAL: Failed to initialize Stratum: " + e.getMessage());
      System.exit(1);
    }

    // Start Quarkus
    Quarkus.run(args);
  }

  /**
   * Creates the necessary directory structure for Stratum
   */
  private static void initializeDirectories() throws IOException {
    String workingDir = System.getProperty("user.dir");

    // Create Stratum directory
    Path stratumPath = Paths.get(workingDir, STRATUM_DIR);
    if (!Files.exists(stratumPath)) {
      Files.createDirectories(stratumPath);
      LOG.info("Created Stratum directory: " + stratumPath);
    }

    // Create Servers directory
    Path serversPath = Paths.get(workingDir, STRATUM_DIR, SERVERS_DIR);
    if (!Files.exists(serversPath)) {
      Files.createDirectories(serversPath);
      LOG.info("Created Servers directory: " + serversPath);
    }
  }

  /**
   * Initializes the browser configuration file
   * 
   * @param browser Browser type ('c' for Chrome, 'f' for Firefox)
   */
  private static void initializeBrowserConfig(String browser) {
    String workingDir = System.getProperty("user.dir");
    String browserFilePath = workingDir + File.separator + STRATUM_DIR +
        File.separator + BROWSER_CONFIG_FILE;

    File browserFile = new File(browserFilePath);

    // Validate browser choice
    char browserChar = browser.toLowerCase().charAt(0);
    if (browserChar != 'c' && browserChar != 'f') {
      LOG.warn("Invalid browser type '" + browser + "', defaulting to Chrome");
      browserChar = 'c';
    }

    try (FileWriter writer = new FileWriter(browserFile)) {
      writer.write(String.valueOf(browserChar));
      LOG.info("Browser configuration set to: " +
          (browserChar == 'c' ? "Chrome" : "Firefox"));
    } catch (IOException e) {
      LOG.error("Failed to write browser configuration file", e);
      throw new RuntimeException("Failed to initialize browser configuration", e);
    }
  }

  /**
   * Initializes the password/API key file
   * 
   * @param password The API key to use
   */
  private static void initializePasswordFile(String password) {
    String workingDir = System.getProperty("user.dir");
    String passwordFilePath = workingDir + File.separator + STRATUM_DIR +
        File.separator + PASSWORD_FILE;

    File passwordFile = new File(passwordFilePath);

    // Validate password
    if (password == null || password.trim().isEmpty()) {
      LOG.warn("Empty password provided, using default");
      password = DEFAULT_PASSWORD;
    }

    try (FileWriter writer = new FileWriter(passwordFile)) {
      writer.write(password);
      LOG.info("API key configuration initialized");

      if (password.equals(DEFAULT_PASSWORD)) {
        LOG.warn("Using default API key! Consider changing it for security.");
      }
    } catch (IOException e) {
      LOG.error("Failed to write password file", e);
      throw new RuntimeException("Failed to initialize password file", e);
    }
  }
}

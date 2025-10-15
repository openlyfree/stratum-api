package com.ethn;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;
import org.openqa.selenium.firefox.FirefoxProfile;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Service responsible for all server business logic including:
 * - Server initialization and JAR downloads
 * - Starting and stopping server processes
 * - Managing server console output
 * - Handling server lifecycle
 */
@ApplicationScoped
public class ServerService {

  private static final Logger LOG = Logger.getLogger(ServerService.class);

  // Constants
  private static final String STRATUM_DIR = "Stratum";
  private static final String SERVERS_DIR = "Servers";
  private static final String BROWSER_CONFIG = "browser.txt";
  private static final int DOWNLOAD_WAIT_TIME_MS = 10000;
  private static final int SELENIUM_WAIT_SECONDS = 30;
  private static final String DEFAULT_BROWSER = "c";

  // JVM Arguments for server startup
  private static final String[] JVM_ARGS = {
      "java", "-Xmx1024M", "-Xms1024M", "-jar"
  };

  // In-memory storage for output streams and processes - cannot be persisted to
  // database
  private final Map<String, OutputStream> serverOutputStreams = new ConcurrentHashMap<>();
  private final Map<String, Process> serverProcesses = new ConcurrentHashMap<>();

  /**
   * Gets the output stream for a running server
   * 
   * @param serverName The server name
   * @return The output stream or null if not found
   */
  public OutputStream getServerOutputStream(String serverName) {
    return serverOutputStreams.get(serverName);
  }

  /**
   * Initializes a server by downloading the JAR if necessary
   * 
   * @param serverName The server name
   */
  @Transactional
  public void initializeServer(String serverName) {
    Server server = Server.findById(serverName);
    if (server == null) {
      throw new IllegalArgumentException("Server " + serverName + " not found");
    }

    server.setStateEnum(ServerState.INITIALIZING);
    server.persist();

    try {
      String serverDownloadDir = getServerDirectory(serverName);
      File downloadDirectory = new File(serverDownloadDir);

      // Try to find the JAR first
      String jarPath = findJarFile(downloadDirectory);

      if (jarPath == null) {
        LOG.info("JAR not found locally for " + serverName + ". Attempting to download...");
        downloadServerJar(serverName, server.getLoader());
        // After attempting download, try to find the JAR again
        jarPath = findJarFile(downloadDirectory);
      }

      if (jarPath == null) {
        server.setStateEnum(ServerState.ERROR);
        server.persist();
        throw new RuntimeException("Failed to find or download server JAR for " + serverName);
      }

      server.setJarPath(jarPath);
      server.setStateEnum(ServerState.READY);
      server.persist();

      LOG.info("Server " + serverName + " initialized successfully");
    } catch (Exception e) {
      LOG.error("Failed to initialize server " + serverName, e);
      server.setStateEnum(ServerState.ERROR);
      server.persist();
      throw e;
    }
  }

  /**
   * Starts a server process
   * 
   * @param serverName The server name
   */
  @Transactional
  public void run(String serverName) {
    Server server = Server.findById(serverName);
    if (server == null) {
      LOG.error("Server " + serverName + " not found");
      throw new IllegalArgumentException("Server not found: " + serverName);
    }

    // Initialize if not yet initialized
    if (server.getJarPath() == null) {
      LOG.info("Server " + serverName + " not initialized. Initializing now...");
      initializeServer(serverName);
      server = Server.findById(serverName); // Refresh
    }

    if (server.isRunning()) {
      LOG.warn("Server " + serverName + " is already running");
      return;
    }

    File jarFile = new File(server.getJarPath());
    File serverDir = jarFile.getParentFile();

    if (!serverDir.exists()) {
      LOG.error("Server directory does not exist: " + serverDir.getAbsolutePath());
      throw new IllegalStateException("Server directory does not exist");
    }

    // Create EULA file if it doesn't exist
    createEulaFile(serverDir);

    // Build process command
    ProcessBuilder processBuilder = new ProcessBuilder();
    String[] command = new String[JVM_ARGS.length + 2];
    System.arraycopy(JVM_ARGS, 0, command, 0, JVM_ARGS.length);
    command[JVM_ARGS.length] = server.getJarPath();
    command[JVM_ARGS.length + 1] = "nogui";

    processBuilder.command(command);
    processBuilder.directory(serverDir);
    processBuilder.redirectErrorStream(true);

    try {
      Process process = processBuilder.start();

      // Store process and output stream
      serverProcesses.put(serverName, process);
      OutputStream outputStream = process.getOutputStream();
      serverOutputStreams.put(serverName, outputStream);

      // Update server state and PID
      server.setStateEnum(ServerState.RUNNING);
      server.setPid((int) process.pid());
      server.persist();

      // Start thread to read server output asynchronously
      startOutputReaderThread(serverName, process);

      LOG.info("Server " + serverName + " started successfully with PID " + process.pid());

    } catch (IOException e) {
      LOG.error("Failed to start server " + serverName, e);
      server.setStateEnum(ServerState.READY);
      server.persist();
      cleanupServerResources(serverName);
      throw new RuntimeException("Failed to start server: " + e.getMessage(), e);
    }
  }

  /**
   * Stops a running server process
   * 
   * @param serverName The server name
   */
  @Transactional
  public void stop(String serverName) {
    Server server = Server.findById(serverName);
    if (server == null) {
      LOG.error("Server " + serverName + " not found");
      throw new IllegalArgumentException("Server not found: " + serverName);
    }

    Integer pid = server.getPid();
    if (pid == null) {
      LOG.warn("No PID found for server " + serverName);
      return;
    }

    String os = System.getProperty("os.name").toLowerCase();
    String command;

    if (os.contains("win")) {
      command = "taskkill /F /PID " + pid;
    } else if (os.contains("nix") || os.contains("nux") || os.contains("mac")) {
      command = "kill -9 " + pid;
    } else {
      LOG.error("Unsupported operating system: " + os);
      throw new UnsupportedOperationException("Unsupported OS: " + os);
    }

    try {
      ProcessBuilder pb = os.contains("win")
          ? new ProcessBuilder("cmd.exe", "/c", command)
          : new ProcessBuilder("sh", "-c", command);

      Process process = pb.start();
      int exitCode = process.waitFor();

      if (exitCode == 0) {
        LOG.info("Process with PID " + pid + " terminated successfully");
      } else {
        String errorOutput;
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(process.getErrorStream()))) {
          errorOutput = reader.lines().collect(Collectors.joining("\n"));
        }
        LOG.warn("Failed to terminate process with PID " + pid + ". Exit code: " + exitCode +
            ". Error: " + errorOutput);
      }

    } catch (IOException | InterruptedException e) {
      LOG.error("Error stopping server " + serverName, e);
      if (e instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
    } finally {
      // Always cleanup resources and update state
      cleanupServerResources(serverName);
      server.setStateEnum(ServerState.READY);
      server.setPid(null);
      server.persist();
    }
  }

  /**
   * Removes a server including all its files
   * 
   * @param serverName The server name
   */
  @Transactional
  public void remove(String serverName) {
    Server server = Server.findById(serverName);
    if (server == null) {
      LOG.error("Server " + serverName + " not found");
      throw new IllegalArgumentException("Server not found: " + serverName);
    }

    // Stop server if running
    if (server.isRunning()) {
      LOG.info("Stopping server " + serverName + " before removal");
      stop(serverName);
    }

    // Delete server files
    if (server.getJarPath() != null) {
      File jarFile = new File(server.getJarPath());
      File serverDir = jarFile.getParentFile();

      if (serverDir != null && serverDir.exists()) {
        try {
          deleteDirectory(serverDir);
          LOG.info("Deleted server directory: " + serverDir.getAbsolutePath());
        } catch (Exception e) {
          LOG.error("Failed to delete server directory: " + serverDir.getAbsolutePath(), e);
        }
      }
    }

    // Delete from database
    server.delete();
    LOG.info("Server " + serverName + " removed from database");
  }

  // ==================== Private Helper Methods ====================

  /**
   * Gets the directory path for a server
   */
  private String getServerDirectory(String serverName) {
    return System.getProperty("user.dir") + File.separator + STRATUM_DIR +
        File.separator + SERVERS_DIR + File.separator + serverName;
  }

  /**
   * Finds the server JAR file in the specified directory
   */
  private String findJarFile(File directory) {
    if (directory.exists() && directory.isDirectory()) {
      File[] files = directory.listFiles();
      if (files != null) {
        for (File file : files) {
          if (file.isFile() &&
              file.getName().toLowerCase().endsWith(".jar") &&
              !file.getName().toLowerCase().contains("installer")) {
            return file.getAbsolutePath();
          }
        }
      }
    }
    return null;
  }

  /**
   * Downloads the server JAR using Selenium WebDriver
   */
  private void downloadServerJar(String serverName, String serverType) {
    char browser = getBrowserType();
    LOG.info("Downloading " + serverType + " server JAR for " + serverName + " using browser: " + browser);

    String downloadPath = getServerDirectory(serverName);
    File downloadDir = new File(downloadPath);
    if (!downloadDir.exists()) {
      downloadDir.mkdirs();
    }

    WebDriver driver = null;
    try {
      driver = createWebDriver(browser, downloadPath);
      WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(SELENIUM_WAIT_SECONDS));

      switch (serverType.toLowerCase()) {
        case "paper":
          driver.get("https://papermc.io/downloads/all");
          WebElement paperDownloadButton = wait.until(ExpectedConditions.presenceOfElementLocated(
              By.xpath("/html/body/div/main/div/div[2]/div/table/tbody/tr[1]/td[4]/div/div/a")));
          paperDownloadButton.click();
          LOG.info("Paper server download initiated");
          break;

        case "fabric":
          driver.get("https://fabricmc.net/use/server/");
          WebElement fabricDownloadButton = wait.until(ExpectedConditions.presenceOfElementLocated(
              By.xpath("/html/body/main/div/article/div/div[1]/main/div[1]/div[4]/a")));
          fabricDownloadButton.click();
          LOG.info("Fabric server download initiated");
          break;

        default:
          LOG.error("Unsupported server type: " + serverType);
          throw new IllegalArgumentException("Unsupported server type: " + serverType);
      }

      // Wait for download to complete
      Thread.sleep(DOWNLOAD_WAIT_TIME_MS);

    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      LOG.error("Thread interrupted during download", e);
      throw new RuntimeException("Download interrupted", e);
    } catch (Exception e) {
      LOG.error("Error during server JAR download", e);
      throw new RuntimeException("Failed to download server JAR", e);
    } finally {
      if (driver != null) {
        driver.quit();
        LOG.info("Browser closed");
      }
    }
  }

  /**
   * Gets the browser type from configuration file
   */
  private char getBrowserType() {
    String configPath = System.getProperty("user.dir") + File.separator +
        STRATUM_DIR + File.separator + BROWSER_CONFIG;
    File configFile = new File(configPath);

    if (!configFile.exists()) {
      LOG.warn("Browser config file not found, using default: " + DEFAULT_BROWSER);
      return DEFAULT_BROWSER.charAt(0);
    }

    try (BufferedReader reader = new BufferedReader(new FileReader(configFile))) {
      String line = reader.readLine();
      if (line != null && !line.isEmpty()) {
        return line.charAt(0);
      }
    } catch (IOException e) {
      LOG.warn("Error reading browser config file", e);
    }

    return DEFAULT_BROWSER.charAt(0);
  }

  /**
   * Creates a WebDriver instance based on browser type
   */
  private WebDriver createWebDriver(char browser, String downloadPath) {
    switch (browser) {
      case 'f':
        FirefoxOptions firefoxOptions = new FirefoxOptions();
        firefoxOptions.addArguments("--headless");

        FirefoxProfile profile = new FirefoxProfile();
        profile.setPreference("browser.download.folderList", 2);
        profile.setPreference("browser.download.dir", downloadPath);
        profile.setPreference("browser.download.manager.showWhenStarting", false);
        profile.setPreference("browser.helperApps.neverAsk.saveToDisk", "application/java-archive");

        firefoxOptions.setProfile(profile);
        return new FirefoxDriver(firefoxOptions);

      case 'c':
      default:
        ChromeOptions chromeOptions = new ChromeOptions();
        chromeOptions.addArguments("--headless=new");
        chromeOptions.addArguments("--disable-gpu");
        chromeOptions.addArguments("--no-sandbox");

        Map<String, Object> prefs = new HashMap<>();
        prefs.put("download.default_directory", downloadPath);
        prefs.put("download.prompt_for_download", false);
        prefs.put("download.directory_upgrade", true);
        prefs.put("safebrowsing.enabled", true);
        chromeOptions.setExperimentalOption("prefs", prefs);

        return new ChromeDriver(chromeOptions);
    }
  }

  /**
   * Creates the EULA file required by Minecraft servers
   */
  private void createEulaFile(File serverDir) {
    File eulaFile = new File(serverDir, "eula.txt");
    if (!eulaFile.exists()) {
      try (FileWriter writer = new FileWriter(eulaFile)) {
        writer.write("eula=true\n");
        LOG.info("Created eula.txt with 'eula=true'");
      } catch (IOException e) {
        LOG.error("Failed to create eula.txt", e);
        throw new RuntimeException("Failed to create EULA file", e);
      }
    }
  }

  /**
   * Starts a thread to read server output asynchronously
   */
  private void startOutputReaderThread(String serverName, Process process) {
    Thread outputThread = new Thread(() -> {
      try (InputStream inputStream = process.getInputStream();
          BufferedReader reader = new BufferedReader(
              new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {

        String line;
        while ((line = reader.readLine()) != null) {
          final String output = line;
          // Console output is transient, just add to in-memory list
          // Don't persist every line to avoid database overhead
          Server server = Server.findById(serverName);
          if (server != null) {
            server.addConsoleOutput(output);
          }
          LOG.debug("Server " + serverName + " output: " + output);
        }
      } catch (IOException e) {
        LOG.error("Error reading server output for " + serverName, e);
      } finally {
        // Clean up when process ends
        cleanupServerResources(serverName);
        updateServerStateAfterStop(serverName);
        LOG.info("Server " + serverName + " process has ended");
      }
    }, "ServerOutput-" + serverName);

    outputThread.setDaemon(true);
    outputThread.start();
  }

  /**
   * Adds a line to the server's console output
   */
  void addConsoleOutput(String serverName, String output) {
    Server server = Server.findById(serverName);
    if (server != null) {
      server.addConsoleOutput(output);
      server.persist();
    }
  }

  /**
   * Updates server state to READY after it stops
   */
  @Transactional
  void updateServerStateAfterStop(String serverName) {
    Server server = Server.findById(serverName);
    if (server != null) {
      server.setStateEnum(ServerState.READY);
      server.setPid(null);
      server.persist();
    }
  }

  /**
   * Cleans up server resources (processes and streams)
   */
  private void cleanupServerResources(String serverName) {
    // Remove from memory maps
    OutputStream outputStream = serverOutputStreams.remove(serverName);
    if (outputStream != null) {
      try {
        outputStream.close();
      } catch (IOException e) {
        LOG.warn("Error closing output stream for " + serverName, e);
      }
    }

    Process process = serverProcesses.remove(serverName);
    if (process != null && process.isAlive()) {
      process.destroyForcibly();
    }
  }

  /**
   * Recursively deletes a directory and all its contents
   */
  private void deleteDirectory(File directory) {
    File[] allContents = directory.listFiles();
    if (allContents != null) {
      for (File file : allContents) {
        deleteDirectory(file);
      }
    }
    if (directory.delete()) {
      LOG.debug("Deleted: " + directory.getAbsolutePath());
    } else {
      LOG.warn("Failed to delete: " + directory.getAbsolutePath());
    }
  }
}

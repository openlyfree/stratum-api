package com.ethn;

import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.jboss.logging.Logger;

import io.quarkus.runtime.ShutdownEvent;
import jakarta.enterprise.event.Observes;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Main REST resource providing endpoints for server management
 * All endpoint paths are preserved for backward compatibility
 */

/**
 * Main REST resource providing endpoints for server management
 * All endpoint paths are preserved for backward compatibility
 */
@Path("/")
public class MainResource {

  private static final Logger LOG = Logger.getLogger(MainResource.class);

  @Inject
  ServerService serverService;

  private static final ExecutorService executor = Executors.newCachedThreadPool();

  /**
   * Gracefully shutdown the executor service on application shutdown
   */
  void onShutdown(@Observes ShutdownEvent event) {
    LOG.info("Shutting down executor service...");
    executor.shutdown();
    try {
      if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
        executor.shutdownNow();
      }
    } catch (InterruptedException e) {
      executor.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }

  /**
   * GET / - List all servers
   * 
   * @return List of all servers
   */
  @GET
  @Produces(MediaType.APPLICATION_JSON)
  public List<Server> hello() {
    return Server.listAll();
  }

  /**
   * GET /add/{name}/{loader} - Create a new server
   * 
   * @param name   Server name
   * @param loader Server loader type (paper, fabric, etc.)
   * @return Success message
   */
  @GET
  @Path("/add/{name}/{loader}")
  @Transactional
  @Produces(MediaType.APPLICATION_JSON)
  public Map<String, String> makeSer(
      @PathParam("name") String name,
      @PathParam("loader") String loader) {

    // Input validation
    if (name == null || name.trim().isEmpty()) {
      return ApiResponse.simpleError("Server name cannot be empty");
    }

    if (loader == null || loader.trim().isEmpty()) {
      return ApiResponse.simpleError("Loader type cannot be empty");
    }

    // Clean null bytes from input parameters
    String cleanName = name.replace("\0", "").trim();
    String cleanLoader = loader.replace("\0", "").trim().toLowerCase();

    // Check if server already exists
    Server existing = Server.findById(cleanName);
    if (existing != null) {
      return ApiResponse.simpleError("Server with name '" + cleanName + "' already exists");
    }

    // Validate loader type
    if (!cleanLoader.equals("paper") && !cleanLoader.equals("fabric")) {
      return ApiResponse.simpleError("Unsupported loader type. Use 'paper' or 'fabric'");
    }

    try {
      Server server = new Server(cleanName, cleanLoader);
      server.persist();

      // Initialize server in background
      executor.submit(() -> {
        try {
          serverService.initializeServer(cleanName);
        } catch (Exception e) {
          LOG.error("Failed to initialize server " + cleanName, e);
        }
      });

      LOG.info("Created server: " + cleanName + " with loader: " + cleanLoader);
      return ApiResponse.simpleSuccess("Server created successfully");

    } catch (Exception e) {
      LOG.error("Error creating server", e);
      return ApiResponse.simpleError("Failed to create server: " + e.getMessage());
    }
  }

  /**
   * GET /del/{name} - Delete a server
   * 
   * @param name Server name
   * @return Success or error message
   */
  @GET
  @Path("/del/{name}")
  @Transactional
  @Produces(MediaType.APPLICATION_JSON)
  public Map<String, String> delSer(@PathParam("name") String name) {
    if (name == null || name.trim().isEmpty()) {
      return ApiResponse.simpleError("Server name cannot be empty");
    }

    Server server = Server.findById(name);
    if (server == null) {
      return ApiResponse.simpleError("Server '" + name + "' does not exist");
    }

    try {
      serverService.remove(name);
      LOG.info("Removed server: " + name);
      return ApiResponse.simpleSuccess("Server removed successfully");
    } catch (Exception e) {
      LOG.error("Error removing server " + name, e);
      return ApiResponse.simpleError("Failed to remove server: " + e.getMessage());
    }
  }

  /**
   * GET /run/{name} - Start a server
   * 
   * @param name Server name
   * @return Success message
   */
  @GET
  @Path("/run/{name}")
  @Transactional
  @Produces(MediaType.APPLICATION_JSON)
  public Map<String, String> runSer(@PathParam("name") String name) {
    if (name == null || name.trim().isEmpty()) {
      return ApiResponse.simpleError("Server name cannot be empty");
    }

    Server server = Server.findById(name);
    if (server == null) {
      return ApiResponse.simpleError("Server '" + name + "' does not exist");
    }

    if (server.isRunning()) {
      return ApiResponse.simpleResponse("Message", "Server is already running");
    }

    executor.submit(() -> {
      try {
        serverService.run(name);
      } catch (Exception e) {
        LOG.error("Failed to start server " + name, e);
      }
    });

    LOG.info("Starting server: " + name);
    return ApiResponse.simpleSuccess("Server start initiated");
  }

  /**
   * GET /stop/{name} - Stop a running server
   * 
   * @param name Server name
   * @return Success or error message
   */
  @GET
  @Path("/stop/{name}")
  @Transactional
  @Produces(MediaType.APPLICATION_JSON)
  public Map<String, String> stopSer(@PathParam("name") String name) {
    if (name == null || name.trim().isEmpty()) {
      return ApiResponse.simpleError("Server name cannot be empty");
    }

    Server server = Server.findById(name);
    if (server == null) {
      return ApiResponse.simpleError("Server '" + name + "' does not exist");
    }

    if (!server.isRunning()) {
      return ApiResponse.simpleResponse("Message", "Server is not running");
    }

    try {
      serverService.stop(name);
      server.clearConsole();
      server.persist();

      LOG.info("Stopped server: " + name);
      return ApiResponse.simpleSuccess("Server stopped successfully");
    } catch (Exception e) {
      LOG.error("Error stopping server " + name, e);
      return ApiResponse.simpleError("Failed to stop server: " + e.getMessage());
    }
  }
}
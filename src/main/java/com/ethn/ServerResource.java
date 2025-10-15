package com.ethn;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * REST resource for server-specific operations like configuration management,
 * console access, and command execution
 */

/**
 * REST resource for server-specific operations like configuration management,
 * console access, and command execution
 */
@Path("/server")
public class ServerResource {

  private static final Logger LOG = Logger.getLogger(ServerResource.class);

  @Inject
  ServerService serverService;

  /**
   * GET /server/{name} - Get server properties
   * 
   * @param name Server name
   * @return Server properties as key-value pairs
   */
  @GET
  @Produces(MediaType.APPLICATION_JSON)
  @Path("/{name}")
  public Map<String, String> Settings(@PathParam("name") String name) {
    Map<String, String> result = new HashMap<>();

    if (name == null || name.trim().isEmpty()) {
      result.put("Error", "Server name cannot be empty");
      return result;
    }

    Server server = Server.findById(name);
    if (server == null) {
      result.put("Error", "Server '" + name + "' does not exist");
      return result;
    }

    if (server.getJarPath() == null) {
      result.put("Error", "Server is not initialized");
      return result;
    }

    File serverDir = new File(server.getJarPath()).getParentFile();
    File serverPropsFile = new File(serverDir, "server.properties");

    if (!serverPropsFile.exists()) {
      result.put("Message", "Please start the server once so server.properties is generated");
      return result;
    }

    try (FileInputStream fis = new FileInputStream(serverPropsFile)) {
      Properties props = new Properties();
      props.load(fis);
      for (String key : props.stringPropertyNames()) {
        result.put(key, props.getProperty(key));
      }
    } catch (IOException e) {
      LOG.error("Failed to read server.properties for " + name, e);
      result.put("Error", "Failed to read server.properties: " + e.getMessage());
    }

    return result;
  }

  /**
   * GET /server/{name}/{setting}/{newval} - Update a server property
   * 
   * @param name    Server name
   * @param setting Property name to update
   * @param newval  New value for the property
   * @return Success or error message
   */
  @GET
  @Produces(MediaType.APPLICATION_JSON)
  @Path("/{name}/{setting}/{newval}")
  public Map<String, String> SettingEdit(
      @PathParam("name") String name,
      @PathParam("setting") String setting,
      @PathParam("newval") String newval) {

    Map<String, String> result = new HashMap<>();

    // Input validation
    if (name == null || name.trim().isEmpty()) {
      result.put("Error", "Server name cannot be empty");
      return result;
    }

    if (setting == null || setting.trim().isEmpty()) {
      result.put("Error", "Setting name cannot be empty");
      return result;
    }

    if (newval == null) {
      result.put("Error", "New value cannot be null");
      return result;
    }

    Server server = Server.findById(name);
    if (server == null) {
      result.put("Error", "Server '" + name + "' does not exist");
      return result;
    }

    if (server.getJarPath() == null) {
      result.put("Error", "Server is not initialized");
      return result;
    }

    File serverDir = new File(server.getJarPath()).getParentFile();
    File serverPropsFile = new File(serverDir, "server.properties");

    if (!serverPropsFile.exists()) {
      result.put("Error", "Please start the server once so server.properties is generated");
      return result;
    }

    try (FileInputStream fis = new FileInputStream(serverPropsFile)) {
      Properties props = new Properties();
      props.load(fis);

      if (props.getProperty(setting) == null) {
        result.put("Error", "Property '" + setting + "' does not exist");
        return result;
      }

      props.setProperty(setting, newval);

      try (FileOutputStream fos = new FileOutputStream(serverPropsFile)) {
        props.store(fos, "Updated by Stratum API");
        LOG.info("Updated property " + setting + " for server " + name);
      } catch (IOException e) {
        LOG.error("Failed to save server.properties for " + name, e);
        result.put("Error", "Failed to save server.properties: " + e.getMessage());
        return result;
      }

    } catch (IOException e) {
      LOG.error("Failed to edit server.properties for " + name, e);
      result.put("Error", "Failed to edit server.properties: " + e.getMessage());
      return result;
    }

    result.put("Message", "Property updated successfully");
    return result;
  }

  /**
   * GET /server/{name}/console - Get server console output
   * 
   * @param name Server name
   * @return List of console output lines
   */
  @GET
  @Path("/{name}/console")
  @Produces(MediaType.APPLICATION_JSON)
  public List<String> LScons(@PathParam("name") String name) {
    if (name == null || name.trim().isEmpty()) {
      return java.util.Collections.emptyList();
    }

    Server server = Server.findById(name);
    if (server == null) {
      LOG.warn("Attempted to get console for non-existent server: " + name);
      return java.util.Collections.emptyList();
    }

    return server.getConsole();
  }

  /**
   * GET /server/{name}/command/{cmdToRun} - Execute a command on a running server
   * 
   * @param serverName Server name
   * @param cmdToRun   Command to execute
   * @return Success or error response
   */
  @GET
  @Path("/{name}/command/{cmdToRun}")
  @Produces(MediaType.APPLICATION_JSON)
  public Response runCmd(
      @PathParam("name") String serverName,
      @PathParam("cmdToRun") String cmdToRun) {

    // Input validation
    if (serverName == null || serverName.trim().isEmpty()) {
      return Response.status(Response.Status.BAD_REQUEST)
          .entity("{\"error\": \"Server name is required\"}")
          .build();
    }

    if (cmdToRun == null || cmdToRun.trim().isEmpty()) {
      return Response.status(Response.Status.BAD_REQUEST)
          .entity("{\"error\": \"Command is required\"}")
          .build();
    }

    Server server = Server.findById(serverName);
    if (server == null) {
      return Response.status(Response.Status.NOT_FOUND)
          .entity("{\"error\": \"Server not found\"}")
          .build();
    }

    // Check if server is running
    if (!server.isRunning()) {
      return Response.status(Response.Status.BAD_REQUEST)
          .entity("{\"error\": \"Server is not running\"}")
          .build();
    }

    try {
      // Get output stream from ServerService
      OutputStream outputStream = serverService.getServerOutputStream(serverName);

      if (outputStream == null) {
        LOG.error("Server output stream not available for " + serverName);
        return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
            .entity("{\"error\": \"Server output stream not available\"}")
            .build();
      }

      // Add newline to ensure command is executed
      String commandWithNewline = cmdToRun + "\n";
      outputStream.write(commandWithNewline.getBytes(StandardCharsets.UTF_8));
      outputStream.flush();

      LOG.info("Command sent to server " + serverName + ": " + cmdToRun);
      return Response.ok()
          .entity("{\"message\": \"Command sent successfully\"}")
          .build();

    } catch (IOException e) {
      LOG.error("Error writing to server output stream for " + serverName, e);
      return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
          .entity("{\"error\": \"Failed to send command to server\"}")
          .build();
    } catch (Exception e) {
      LOG.error("Unexpected error sending command to " + serverName, e);
      return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
          .entity("{\"error\": \"Internal server error\"}")
          .build();
    }
  }
}

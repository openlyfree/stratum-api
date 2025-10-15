package com.ethn;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Entity representing a Minecraft server instance.
 * Business logic has been moved to ServerService for better separation of
 * concerns.
 */
@Entity
@Table(name = "Servers")
public class Server extends PanacheEntityBase {

  @Id
  @Column(length = 255, nullable = false)
  private String name;

  @Column(name = "State", length = 1)
  private String state;

  @Column(name = "created_at", columnDefinition = "TIMESTAMP DEFAULT CURRENT_TIMESTAMP")
  private LocalDateTime createdAt;

  @Column(name = "loader", length = 50)
  private String loader;

  @Column(name = "jarpath", length = 512)
  private String jarPath;

  @Column(name = "PID")
  private Integer pid;

  /**
   * Transient field for storing console output.
   * Not persisted to database as it can grow very large.
   */
  @Transient
  private List<String> console = new ArrayList<>();

  /**
   * Default constructor required by JPA
   */
  public Server() {
  }

  /**
   * Constructor for creating a new server
   * 
   * @param name   Server name (must be unique)
   * @param loader Server loader type (e.g., "paper", "fabric")
   */
  public Server(String name, String loader) {
    this.name = name;
    this.loader = loader;
    this.createdAt = LocalDateTime.now();
    this.state = ServerState.CREATED.getCode();
  }

  // ==================== Getters and Setters ====================

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getState() {
    return state;
  }

  public void setState(String state) {
    this.state = state;
  }

  /**
   * Gets the state as an enum for type-safe state management
   */
  public ServerState getStateEnum() {
    return ServerState.fromCode(state);
  }

  /**
   * Sets the state using the enum
   */
  public void setStateEnum(ServerState state) {
    this.state = state.getCode();
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public String getLoader() {
    return loader;
  }

  public void setLoader(String loader) {
    this.loader = loader;
  }

  public String getJarPath() {
    return jarPath;
  }

  public void setJarPath(String jarPath) {
    this.jarPath = jarPath;
  }

  public Integer getPid() {
    return pid;
  }

  public void setPid(Integer pid) {
    this.pid = pid;
  }

  public List<String> getConsole() {
    return console;
  }

  public void setConsole(List<String> console) {
    this.console = console;
  }

  /**
   * Adds a line to the console output
   */
  public void addConsoleOutput(String output) {
    if (this.console == null) {
      this.console = new ArrayList<>();
    }
    this.console.add(output);
  }

  /**
   * Clears the console output
   */
  public void clearConsole() {
    if (this.console != null) {
      this.console.clear();
    }
  }

  /**
   * Checks if the server is currently running
   */
  public boolean isRunning() {
    return ServerState.RUNNING.getCode().equals(this.state);
  }

  /**
   * Checks if the server is ready to run
   */
  public boolean isReady() {
    return ServerState.READY.getCode().equals(this.state);
  }

  @Override
  public String toString() {
    return "Server{" +
        "name='" + name + '\'' +
        ", state=" + getStateEnum() +
        ", loader='" + loader + '\'' +
        ", pid=" + pid +
        '}';
  }
}

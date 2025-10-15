package com.ethn;

/**
 * Enum representing the various states a Minecraft server can be in.
 */
public enum ServerState {
  /**
   * Server has been created but not yet initialized
   */
  CREATED("C"),

  /**
   * Server is currently initializing (downloading JAR, setting up)
   */
  INITIALIZING("I"),

  /**
   * Server is ready to run (JAR downloaded, setup complete)
   */
  READY("D"),

  /**
   * Server is currently running
   */
  RUNNING("U"),

  /**
   * Server is in an error state
   */
  ERROR("E");

  private final String code;

  ServerState(String code) {
    this.code = code;
  }

  /**
   * Gets the single-character code representing this state
   * 
   * @return State code
   */
  public String getCode() {
    return code;
  }

  /**
   * Converts a state code to its corresponding ServerState enum
   * 
   * @param code The state code
   * @return The ServerState enum, or READY if not found
   */
  public static ServerState fromCode(String code) {
    if (code == null) {
      return READY;
    }
    for (ServerState state : values()) {
      if (state.code.equals(code)) {
        return state;
      }
    }
    return READY;
  }
}

/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.data.v2.jobs;

import java.io.Serial;
import java.io.Serializable;

/**
 * A preservation action that can be given to restricted users: its alias, the
 * role that allows it and the plugin that runs it.
 */
public class PreservationActionInfo implements Serializable {

  @Serial
  private static final long serialVersionUID = 2836472940123857164L;

  private String alias;
  private String role;
  private PluginInfo plugin;

  public PreservationActionInfo() {
    // empty constructor
  }

  public PreservationActionInfo(String alias, String role, PluginInfo plugin) {
    this.alias = alias;
    this.role = role;
    this.plugin = plugin;
  }

  public String getAlias() {
    return alias;
  }

  public void setAlias(String alias) {
    this.alias = alias;
  }

  public String getRole() {
    return role;
  }

  public void setRole(String role) {
    this.role = role;
  }

  public PluginInfo getPlugin() {
    return plugin;
  }

  public void setPlugin(PluginInfo plugin) {
    this.plugin = plugin;
  }
}

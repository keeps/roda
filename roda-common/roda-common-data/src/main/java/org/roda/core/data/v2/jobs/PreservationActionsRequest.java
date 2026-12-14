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
import java.util.ArrayList;
import java.util.List;

public class PreservationActionsRequest implements Serializable {

  @Serial
  private static final long serialVersionUID = 6619832740512983417L;

  private List<String> aliases = new ArrayList<>();

  public PreservationActionsRequest() {
    // empty constructor
  }

  public PreservationActionsRequest(List<String> aliases) {
    this.aliases = aliases;
  }

  public List<String> getAliases() {
    return aliases;
  }

  public void setAliases(List<String> aliases) {
    this.aliases = aliases;
  }
}

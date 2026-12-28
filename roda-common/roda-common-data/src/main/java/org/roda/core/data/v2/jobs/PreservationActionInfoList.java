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

public class PreservationActionInfoList implements Serializable {

  @Serial
  private static final long serialVersionUID = -4127396620473185521L;

  private List<PreservationActionInfo> actions = new ArrayList<>();

  public PreservationActionInfoList() {
    // empty constructor
  }

  public PreservationActionInfoList(List<PreservationActionInfo> actions) {
    this.actions = actions;
  }

  public List<PreservationActionInfo> getActions() {
    return actions;
  }

  public void setActions(List<PreservationActionInfo> actions) {
    this.actions = actions;
  }
}

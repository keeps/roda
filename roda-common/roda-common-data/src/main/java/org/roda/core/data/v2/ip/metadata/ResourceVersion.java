/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.data.v2.ip.metadata;

import java.io.Serial;
import java.io.Serializable;
import java.util.Comparator;
import java.util.Date;
import java.util.Map;

public class ResourceVersion implements Serializable {

  /** Most recent first. Long.compare avoids the int overflow of (int) (a - b) when dates differ by > ~24.8 days. */
  public static final Comparator<ResourceVersion> NEWEST_FIRST = (v1, v2) -> Long
    .compare(v2.getCreatedDate().getTime(), v1.getCreatedDate().getTime());

  @Serial
  private static final long serialVersionUID = 2525596853384201705L;

  private String id;
  private Date createdDate;
  private Map<String, String> properties;

  public ResourceVersion() {
    // empty constructor
  }

  public ResourceVersion(String id, Date createdDate, Map<String, String> properties) {
    this.id = id;
    this.createdDate = createdDate;
    this.properties = properties;
  }

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public Date getCreatedDate() {
    return createdDate;
  }

  public void setCreatedDate(Date createdDate) {
    this.createdDate = createdDate;
  }

  public Map<String, String> getProperties() {
    return properties;
  }

  public void setProperties(Map<String, String> properties) {
    this.properties = properties;
  }
}

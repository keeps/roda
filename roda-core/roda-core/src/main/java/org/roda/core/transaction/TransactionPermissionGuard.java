/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.transaction;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.roda.core.data.exceptions.GenericException;
import org.roda.core.data.exceptions.RODAException;
import org.roda.core.data.v2.ip.AIP;
import org.roda.core.data.v2.ip.File;
import org.roda.core.data.v2.ip.Permissions.PermissionType;
import org.roda.core.data.v2.ip.Representation;
import org.roda.core.data.v2.ip.metadata.DescriptiveMetadata;
import org.roda.core.data.v2.ip.metadata.OtherMetadata;
import org.roda.core.data.v2.ip.metadata.PreservationMetadata;
import org.roda.core.data.v2.ip.metadata.TechnicalMetadata;
import org.roda.core.data.v2.jobs.Job;
import org.roda.core.data.v2.jobs.Report;
import org.roda.core.data.v2.log.LogEntry;
import org.roda.core.data.v2.risks.Risk;
import org.roda.core.data.v2.risks.RiskIncidence;
import org.roda.core.data.v2.user.User;
import org.roda.core.entity.transaction.OperationType;
import org.roda.core.model.LiteRODAObjectFactory;
import org.roda.core.model.ModelService;
import org.roda.core.security.ObjectAccess;

/**
 * Refuses the writes a job created by a restricted user is not allowed to do:
 * on AIPs (and what is inside them) where the creator lacks the permission, the
 * creation of AIPs, and any class outside of the ones preservation actions
 * write to. Permissions are read from the main model, already committed, and
 * the AIP lock taken before each write keeps them from changing meanwhile.
 */
public class TransactionPermissionGuard {
  private static final Set<String> INSIDE_AIP = Set.of(Representation.class.getName(), File.class.getName(),
    DescriptiveMetadata.class.getName(), OtherMetadata.class.getName(), TechnicalMetadata.class.getName());
  private static final Set<String> ALWAYS_ALLOWED = Set.of(Job.class.getName(), Report.class.getName(),
    LogEntry.class.getName(), RiskIncidence.class.getName());

  private final User creator;
  private final ModelService mainModelService;
  private final Map<String, Boolean> allowed = new HashMap<>();

  public TransactionPermissionGuard(User creator, ModelService mainModelService) {
    this.creator = creator;
    this.mainModelService = mainModelService;
  }

  public void checkWrite(String liteInfo, OperationType operation) {
    String[] parts = liteInfo.split(LiteRODAObjectFactory.SEPARATOR_REGEX);
    String className = parts[0];
    if (ALWAYS_ALLOWED.contains(className)
      || (Risk.class.getName().equals(className) && operation == OperationType.CREATE)
      || (PreservationMetadata.class.getName().equals(className) && parts.length == 2)) {
      return;
    }

    boolean onAIP = AIP.class.getName().equals(className) && operation != OperationType.CREATE;
    boolean insideAIP = INSIDE_AIP.contains(className) || PreservationMetadata.class.getName().equals(className);
    if ((!onAIP && !insideAIP) || parts.length < 2) {
      throw refused(liteInfo, operation);
    }

    PermissionType needed = operation == OperationType.DELETE ? PermissionType.DELETE : PermissionType.UPDATE;
    String aipId = decode(parts[1], liteInfo, operation);
    if (!allowed.computeIfAbsent(aipId + "|" + needed, key -> allowsOnAIP(aipId, needed))) {
      throw refused(liteInfo, operation);
    }
  }

  private boolean allowsOnAIP(String aipId, PermissionType needed) {
    try {
      return ObjectAccess.allows(creator, mainModelService.retrieveAIP(aipId), needed);
    } catch (RODAException e) {
      return false;
    }
  }

  private String decode(String id, String liteInfo, OperationType operation) {
    try {
      return LiteRODAObjectFactory.decodeId(id);
    } catch (GenericException e) {
      throw refused(liteInfo, operation);
    }
  }

  private IllegalStateException refused(String liteInfo, OperationType operation) {
    return new IllegalStateException(
      "The user '" + creator.getName() + "' is not allowed to " + operation + " " + liteInfo + " in this job");
  }
}

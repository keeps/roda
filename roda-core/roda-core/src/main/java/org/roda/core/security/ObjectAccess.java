/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.core.security;

import org.roda.core.data.exceptions.AuthorizationDeniedException;
import org.roda.core.data.v2.IsRODAObject;
import org.roda.core.data.v2.ip.HasPermissions;
import org.roda.core.data.v2.ip.Permissions;
import org.roda.core.data.v2.ip.Permissions.PermissionType;
import org.roda.core.data.v2.user.User;
import org.roda.core.model.utils.UserUtility;

/**
 * Whether a user may act on one object of the model, given the permissions
 * stored on that object.
 */
public final class ObjectAccess {

  private ObjectAccess() {
    // do nothing
  }

  /**
   * Whether the user, or one of their groups, holds the needed permission on the
   * object. Objects without permissions (other classes, or jobs created before
   * restricted preservation actions) are only allowed to administrators.
   */
  public static boolean allows(User user, IsRODAObject object, PermissionType needed) {
    if (user == null || object == null || needed == null) {
      return false;
    }
    if (UserUtility.isAdministrator(user)) {
      return true;
    }
    Permissions permissions = permissionsOf(object);
    if (permissions == null) {
      return false;
    }
    if (permissions.getUserPermissions(user.getName()).contains(needed)) {
      return true;
    }
    return user.getGroups().stream().anyMatch(group -> permissions.getGroupPermissions(group).contains(needed));
  }

  /**
   * Like {@link #allows(User, IsRODAObject, PermissionType)}, but throws when
   * the user is not allowed.
   */
  public static void check(User user, IsRODAObject object, PermissionType needed)
    throws AuthorizationDeniedException {
    if (!allows(user, object, needed)) {
      String id = object == null ? null : object.getId();
      throw new AuthorizationDeniedException("The user doesn't have " + needed + " permission on " + id);
    }
  }

  /**
   * The permissions stored on the object, or {@code null} if it has none.
   */
  public static Permissions permissionsOf(IsRODAObject object) {
    return object instanceof HasPermissions hasPermissions ? hasPermissions.getPermissions() : null;
  }
}

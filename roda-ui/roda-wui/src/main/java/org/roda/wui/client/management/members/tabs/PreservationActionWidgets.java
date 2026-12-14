/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.client.management.members.tabs;

import java.util.List;

import org.roda.core.data.v2.jobs.CertificateInfo;
import org.roda.core.data.v2.jobs.PluginInfo;
import org.roda.wui.client.common.BadgePanel;

import com.google.gwt.core.client.GWT;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.Label;

import config.i18n.client.ClientMessages;

/**
 * Pieces shared by the preservation actions tab and the dialog that adds them.
 */
public final class PreservationActionWidgets {
  private static final ClientMessages messages = GWT.create(ClientMessages.class);

  private PreservationActionWidgets() {
    // do nothing
  }

  public static String categoryStyle(PluginInfo plugin) {
    List<String> categories = plugin.getCategories();
    if (categories == null || categories.isEmpty()) {
      return "plugin-list-item-new";
    }
    return "plugin-list-item-new-" + categories.get(0).toLowerCase().replaceAll("\\s+", "-");
  }

  /**
   * The plugin's certificate badge (e.g. Built-in), its version and a badge per
   * category (e.g. Maintenance).
   */
  public static FlowPanel buildTags(PluginInfo plugin) {
    FlowPanel tags = new FlowPanel();
    tags.addStyleName("preservation-action-tags");

    tags.add(buildCertificateBadge(plugin.getCertificateInfo()));

    if (plugin.getVersion() != null) {
      Label version = new Label(plugin.getVersion());
      version.addStyleName("plugin-header-subtitle");
      tags.add(version);
    }

    if (plugin.getCategories() != null) {
      for (String category : plugin.getCategories()) {
        BadgePanel badge = new BadgePanel();
        badge.setIconClass("badge-icon-" + category);
        badge.addStyleName("badge-panel-secondary");
        badge.setText(messages.showPluginCategories(category));
        tags.add(badge);
      }
    }
    return tags;
  }

  private static BadgePanel buildCertificateBadge(CertificateInfo info) {
    BadgePanel badge = new BadgePanel();
    CertificateInfo.CertificateStatus status = info == null ? null : info.getCertificateStatus();
    badge.setText(messages.pluginLicenseStatus(status));
    if (CertificateInfo.CertificateStatus.INTERNAL.equals(status)
      || CertificateInfo.CertificateStatus.VERIFIED.equals(status)) {
      badge.setIconClass("badge-icon-plugin-verified");
      badge.addStyleName("badge-panel-success");
    } else {
      badge.setIconClass("badge-icon-invalid");
      badge.addStyleName("badge-panel-danger");
    }
    return badge;
  }
}

/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE file at the root of the source
 * tree and available online at
 *
 * https://github.com/keeps/roda
 */
package org.roda.wui.client.browse.bundle;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;

import org.testng.Assert;
import org.testng.annotations.Test;

public class BinaryVersionBundleSortTest {

  private static final long DAY = 24L * 60 * 60 * 1000;

  private static BinaryVersionBundle version(String id, long time) {
    return new BinaryVersionBundle(id, new Date(time), new HashMap<>());
  }

  @Test
  public void oldSubtractionCastOverflowsBeyond25Days() {
    long t = 1_700_000_000_000L;
    // versions 30 days apart: the difference does not fit in an int
    Assert.assertTrue((int) ((t + 30 * DAY) - t) < 0, "30 days in ms wraps to negative when cast to int");
  }

  @Test
  public void newestFirstOrdersVersionsMoreThan25DaysApart() {
    long t = 1_700_000_000_000L;
    List<BinaryVersionBundle> list = new ArrayList<>();
    list.add(version("oldest", t));
    list.add(version("newest", t + 90 * DAY));
    list.add(version("middle", t + 30 * DAY));

    list.sort(BinaryVersionBundle.NEWEST_FIRST);

    Assert.assertEquals(list.get(0).getId(), "newest");
    Assert.assertEquals(list.get(1).getId(), "middle");
    Assert.assertEquals(list.get(2).getId(), "oldest");
  }
}

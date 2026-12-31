package app.hypou.nativepreview;

import app.hypou.account.AccountVault;
import app.hypou.bridge.AndroidListingVideoCredentialVaults;
import app.hypou.bridge.HostGraph;
import app.hypou.bridge.InstalledHost;
import io.ktor.client.engine.HttpClientEngine;
import kotlinx.coroutines.flow.StateFlow;

/**
 * androidTest only. Uses the existing JVM-public Kotlin-internal constructors
 * with a synthetic AccountVault and MockEngine; no new app-facing fixture API,
 * reflection, production credentials or provider client.
 */
final class SyntheticListingVideoHost {
    private SyntheticListingVideoHost() {}
    static final class Slot {
        final AccountVault vault;
        final StateFlow<?> revision;
        Slot(AccountVault vault, StateFlow<?> revision) {
            this.vault = vault;
            this.revision = revision;
        }
    }
    static Slot observed(AccountVault base) {
        AndroidListingVideoCredentialVaults.Opened opened =
            new AndroidListingVideoCredentialVaults().open("fixture-private-scope", base, true);
        if (opened.getRevision() == null) throw new IllegalStateException("synthetic slot not observed");
        return new Slot(opened.getVault(), opened.getRevision());
    }
    static InstalledHost build(HostGraph graph, HttpClientEngine fixtureEngine, Slot slot) {
        return new InstalledHost(graph, fixtureEngine, null, slot.revision);
    }
}

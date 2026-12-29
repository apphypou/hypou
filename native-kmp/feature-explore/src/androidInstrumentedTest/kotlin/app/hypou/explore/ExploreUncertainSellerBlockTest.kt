package app.hypou.explore

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExploreUncertainSellerBlockTest {
    @Test fun committedBlockHiddenProfileRecoversOnlyOwnExactReceipt() = UncertainSellerBlockFixture.verifiedRecovery()
    @Test fun malformedOrAbsentReceiptAndKnownDenialNeverBypassVisibility() = UncertainSellerBlockFixture.refusalAndReconfirmation()
}

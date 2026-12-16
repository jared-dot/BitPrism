package com.prism.music

import com.prism.music.data.update.ReleasePolicy
import org.junit.Test

class ReleasePolicyTest {
    @Test fun updatesUseTheRenamedRepositoryWithoutChangingAssetCompatibility() {
        check(ReleasePolicy.CURRENT_REPOSITORY == "jared-dot/BitPrism")
        check(ReleasePolicy.apkName("Prism-Glass.apk"))
        check(ReleasePolicy.apkName("BitPrism-v1.0.8.apk"))
    }
    @Test fun acceptsOnlyPublishedReleaseApkNames() {
        check(ReleasePolicy.apkName("Prism-Glass.apk"));check(ReleasePolicy.apkName("BitPrism-v1.0.8.apk"))
        check(!ReleasePolicy.apkName("source.zip"));check(!ReleasePolicy.apkName("BitPrism.apk.exe"));check(!ReleasePolicy.apkName("Other.apk"))
    }
    @Test fun stableChannelAndVersionCode() {
        check(!ReleasePolicy.eligible(true,false,true));check(!ReleasePolicy.eligible(false,true,false));check(ReleasePolicy.eligible(false,true,true))
        check(ReleasePolicy.newer(9,10));check(!ReleasePolicy.newer(10,9));check(!ReleasePolicy.newer(10,10))
    }
    @Test fun packageAndSignerMustMatch() {
        val signed=setOf("fixture")
        check(ReleasePolicy.compatible("p","p",8,9,signed,signed))
        check(!ReleasePolicy.compatible("p","q",8,9,signed,signed));check(!ReleasePolicy.compatible("p","p",8,9,signed,setOf("other")))
        check(!ReleasePolicy.compatible("p","p",8,9,emptySet(),emptySet()))
    }
    @Test fun malformedOrConflictingDigestsNeverBecomeMissingDigests() {
        val hash = "a".repeat(64)
        check(ReleasePolicy.validDigests(null, null))
        check(ReleasePolicy.validDigests("sha256:$hash", hash))
        check(!ReleasePolicy.validDigests("invalid", null))
        check(!ReleasePolicy.validDigests(hash, ""))
        check(!ReleasePolicy.validDigests(hash, "b".repeat(64)))
    }
    @Test fun redirectsAndDigestsAreConstrained() {
        check(ReleasePolicy.trusted("release-assets.githubusercontent.com",true));check(!ReleasePolicy.trusted("github.com.evil.test",true));check(!ReleasePolicy.trusted("github.com",false))
        check(ReleasePolicy.sha256("sha256:"+"a".repeat(64))=="a".repeat(64));check(ReleasePolicy.sha256("invalid")==null)
    }
}

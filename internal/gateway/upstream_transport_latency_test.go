package gateway

import (
	"crypto/tls"
	"testing"
	"time"
)

func TestPlainVendorTransportEnablesTLSSessionCacheAndFastDial(t *testing.T) {
	tr := plainVendorTransport(30 * time.Second)
	if tr.TLSClientConfig == nil || tr.TLSClientConfig.ClientSessionCache == nil {
		t.Fatal("expected TLSClientConfig with non-nil ClientSessionCache")
	}
	if tr.DialContext == nil {
		t.Fatal("expected non-nil DialContext with tuned KeepAlive and FallbackDelay")
	}
	if tr.MaxIdleConnsPerHost < 16 {
		t.Fatalf("MaxIdleConnsPerHost = %d, want >= 16", tr.MaxIdleConnsPerHost)
	}
	if tr.IdleConnTimeout < 120*time.Second {
		t.Fatalf("IdleConnTimeout = %v, want >= 120s", tr.IdleConnTimeout)
	}

	// Verify custom upstreamTLS (used by tests) is cloned without mutating it.
	was := upstreamTLS
	custom := &tls.Config{InsecureSkipVerify: true}
	upstreamTLS = custom
	t.Cleanup(func() { upstreamTLS = was })

	trCustom := plainVendorTransport(10 * time.Second)
	if trCustom.TLSClientConfig == custom {
		t.Fatal("expected upstreamTLS to be cloned, not mutated in place")
	}
	if !trCustom.TLSClientConfig.InsecureSkipVerify || trCustom.TLSClientConfig.ClientSessionCache == nil {
		t.Fatalf("cloned TLS config lost custom flags or ClientSessionCache: %+v", trCustom.TLSClientConfig)
	}
	if custom.ClientSessionCache != nil {
		t.Fatal("custom upstreamTLS should not have been mutated")
	}
}

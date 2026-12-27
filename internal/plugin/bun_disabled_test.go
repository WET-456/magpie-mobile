package plugin

import (
	"context"
	"strings"
	"testing"
)

func TestBunDisabledWhenNone(t *testing.T) {
	for _, v := range []string{"none", "NONE", " none "} {
		t.Run(v, func(t *testing.T) {
			t.Setenv("MAGPIE_BUN", v)
			if HasBun() {
				t.Fatalf("HasBun() = true with MAGPIE_BUN=%q, want false", v)
			}
			if bunOutgrown() {
				t.Fatalf("bunOutgrown() = true with MAGPIE_BUN=%q, want false", v)
			}
			exe, err := Bun(context.Background())
			if err == nil || !strings.Contains(err.Error(), "disabled") || exe != "" {
				t.Fatalf("Bun() = (%q, %v), want empty path and disabled error", exe, err)
			}
		})
	}
}

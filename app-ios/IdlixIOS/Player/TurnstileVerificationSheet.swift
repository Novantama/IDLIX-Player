import SwiftUI
import WebKit

struct TurnstileVerificationSheet: View {
    let challenge: PlaybackVerificationChallenge
    let onToken: (String) -> Void
    let onCancel: () -> Void

    @State private var reloadTrigger = 0
    @State private var statusText = "Selesaikan verifikasi keamanan Cloudflare untuk mulai menonton."

    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                Text(statusText)
                    .font(.subheadline)
                    .foregroundColor(IdlixTheme.textMuted)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal)

                TurnstileWebView(
                    challenge: challenge,
                    reloadTrigger: reloadTrigger,
                    onToken: onToken,
                    onError: { err in
                        statusText = "Verifikasi gagal (\(err)). Ketuk Muat Ulang untuk mencoba lagi."
                    }
                )
                .frame(maxWidth: .infinity, minHeight: 220, maxHeight: 360)
                .background(Color(hex: 0x1A1A1A))
                .clipShape(RoundedRectangle(cornerRadius: 12))
                .padding(.horizontal)

                Button {
                    statusText = "Memuat ulang verifikasi..."
                    reloadTrigger += 1
                } label: {
                    Label("Muat Ulang Verifikasi", systemImage: "arrow.clockwise")
                        .font(.subheadline.weight(.semibold))
                        .padding(.horizontal, 18)
                        .padding(.vertical, 10)
                        .background(IdlixTheme.surfaceVariantDark)
                        .foregroundColor(.white)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                }

                Spacer()
            }
            .padding(.top, 16)
            .background(IdlixTheme.backgroundDark.ignoresSafeArea())
            .navigationTitle("Verifikasi Keamanan")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Batal") { onCancel() }
                        .foregroundColor(IdlixTheme.idlixRed)
                }
            }
        }
        .preferredColorScheme(.dark)
    }
}

private struct TurnstileWebView: UIViewRepresentable {
    let challenge: PlaybackVerificationChallenge
    let reloadTrigger: Int
    let onToken: (String) -> Void
    let onError: (String) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onToken: onToken, onError: onError)
    }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.websiteDataStore = WKWebsiteDataStore.default()
        config.allowsInlineMediaPlayback = true
        let contentController = WKUserContentController()
        contentController.add(context.coordinator, name: "IdlixTurnstile")
        config.userContentController = contentController

        let webView = WKWebView(frame: .zero, configuration: config)
        webView.isOpaque = false
        webView.backgroundColor = UIColor(red: 26/255, green: 26/255, blue: 26/255, alpha: 1.0)
        webView.scrollView.backgroundColor = webView.backgroundColor
        context.coordinator.load(webView: webView, challenge: challenge)
        context.coordinator.lastReloadTrigger = reloadTrigger
        return webView
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {
        if context.coordinator.lastReloadTrigger != reloadTrigger {
            context.coordinator.lastReloadTrigger = reloadTrigger
            context.coordinator.resetDelivered()
            context.coordinator.load(webView: uiView, challenge: challenge)
        }
    }

    static func dismantleUIView(_ uiView: WKWebView, coordinator: Coordinator) {
        uiView.configuration.userContentController.removeScriptMessageHandler(forName: "IdlixTurnstile")
        uiView.stopLoading()
    }

    final class Coordinator: NSObject, WKScriptMessageHandler {
        let onToken: (String) -> Void
        let onError: (String) -> Void
        var lastReloadTrigger = 0
        private var delivered = false

        init(onToken: @escaping (String) -> Void, onError: @escaping (String) -> Void) {
            self.onToken = onToken
            self.onError = onError
        }

        func resetDelivered() {
            delivered = false
        }

        func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
            guard message.name == "IdlixTurnstile",
                  let dict = message.body as? [String: Any],
                  let type = dict["type"] as? String else { return }
            let value = (dict["value"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            if type == "token" && !value.isEmpty && !delivered {
                delivered = true
                DispatchQueue.main.async { self.onToken(value) }
            } else if type == "error" {
                DispatchQueue.main.async { self.onError(value.isEmpty ? "turnstile_error" : value) }
            }
        }

        func load(webView: WKWebView, challenge: PlaybackVerificationChallenge) {
            let originString = challenge.originUrl.hasSuffix("/") ? challenge.originUrl : "\(challenge.originUrl)/"
            guard let originURL = URL(string: originString) else { return }
            let html = Self.buildHTML(siteKey: challenge.siteKey, action: challenge.action)
            Task { @MainActor in
                await PersistentCookieStore.shared.syncCookiesToWKWebView(
                    originURL: originURL,
                    deviceId: IdlixAPIClient.shared.deviceId
                )
                webView.loadHTMLString(html, baseURL: originURL)
            }
        }

        private static func jsQuoted(_ value: String) -> String {
            let data = (try? JSONEncoder().encode(value)) ?? Data("\"\"".utf8)
            return String(data: data, encoding: .utf8) ?? "\"\""
        }

        private static func buildHTML(siteKey: String, action: String) -> String {
            let quotedKey = jsQuoted(siteKey)
            let quotedAction = jsQuoted(action.isEmpty ? "play" : action)
            return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <style>
                html, body {
                  margin: 0; padding: 0; background: #1A1A1A;
                  display: flex; align-items: center; justify-content: center;
                  min-height: 100vh; overflow: hidden;
                }
              </style>
              <script>
                function postMsg(type, value) {
                  try {
                    window.webkit.messageHandlers.IdlixTurnstile.postMessage({ type: type, value: String(value || '') });
                  } catch (e) {}
                }
                window.onTurnstileReady = function() {
                  try {
                    if (!window.turnstile) { postMsg('error', 'turnstile_unavailable'); return; }
                    var delivered = false;
                    var deliver = function(token) {
                      if (delivered || !token) return;
                      delivered = true;
                      postMsg('token', token);
                    };
                    var widgetId = window.turnstile.render('#turnstile-container', {
                      sitekey: \(quotedKey),
                      action: \(quotedAction),
                      theme: 'dark',
                      appearance: 'always',
                      callback: function(token) { deliver(token); },
                      'error-callback': function(code) { postMsg('error', code || 'turnstile_error'); },
                      'expired-callback': function() { postMsg('error', 'token_expired'); }
                    });
                    var timer = setInterval(function() {
                      if (delivered) { clearInterval(timer); return; }
                      try {
                        var resp = window.turnstile.getResponse(widgetId);
                        if (resp) { clearInterval(timer); deliver(resp); }
                      } catch (_) {}
                    }, 400);
                  } catch (e) {
                    postMsg('error', e && e.message ? e.message : 'render_error');
                  }
                };
              </script>
              <script src="https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit&onload=onTurnstileReady" async defer onerror="postMsg('error','script_load_failed')"></script>
            </head>
            <body>
              <div id="turnstile-container"></div>
            </body>
            </html>
            """
        }
    }
}

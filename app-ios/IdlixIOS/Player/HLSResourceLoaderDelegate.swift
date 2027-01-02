import Foundation
import AVFoundation

enum HLSPlaylistRewriter {
    static let customHTTPScheme = "idlix-hls"
    static let customHTTPSScheme = "idlix-hlss"

    static func customSchemeURL(from url: URL) -> URL? {
        guard var comps = URLComponents(url: url, resolvingAgainstBaseURL: false) else { return nil }
        switch comps.scheme?.lowercased() {
        case "https": comps.scheme = customHTTPSScheme
        case "http": comps.scheme = customHTTPScheme
        default: return url
        }
        return comps.url
    }

    static func realURL(from customURL: URL) -> URL? {
        guard var comps = URLComponents(url: customURL, resolvingAgainstBaseURL: false) else { return nil }
        switch comps.scheme?.lowercased() {
        case customHTTPSScheme: comps.scheme = "https"
        case customHTTPScheme: comps.scheme = "http"
        default: return customURL
        }
        return comps.url
    }

    static func rewrite(playlist: String, finalURL: URL, masterQuery: String?) -> String {
        let fallbackQuery = (masterQuery?.isEmpty == false) ? masterQuery! : (finalURL.query ?? "")

        func resolveAndPreserve(_ rawURI: String, forceCustomSchemeForPlaylist: Bool) -> String {
            let trimmed = rawURI.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !trimmed.isEmpty, let resolved = URL(string: trimmed, relativeTo: finalURL)?.absoluteURL else {
                return rawURI
            }
            var targetStr = resolved.absoluteString
            let hasTokenParam: Bool = {
                guard let comps = URLComponents(url: resolved, resolvingAgainstBaseURL: false) else { return false }
                return comps.queryItems?.contains(where: { $0.name == "t" }) == true
            }()
            if !fallbackQuery.isEmpty && !hasTokenParam {
                let sep = targetStr.contains("?") ? "&" : "?"
                targetStr = "\(targetStr)\(sep)\(fallbackQuery)"
            }
            let lowerPath = resolved.path.lowercased()
            let isSubPlaylist = lowerPath.hasSuffix(".m3u8") || lowerPath.hasSuffix(".m3u")
            if forceCustomSchemeForPlaylist && isSubPlaylist,
               let targetURL = URL(string: targetStr),
               let custom = customSchemeURL(from: targetURL) {
                return custom.absoluteString
            }
            return targetStr
        }

        let lines = playlist.components(separatedBy: .newlines)
        var rewritten: [String] = []
        for line in lines {
            let trimmed = line.trimmingCharacters(in: .whitespaces)
            if trimmed.isEmpty {
                rewritten.append(line)
                continue
            }
            if trimmed.hasPrefix("#") {
                var updatedLine = line
                if let regex = try? NSRegularExpression(pattern: "URI=\"([^\"]+)\"") {
                    let nsLine = line as NSString
                    let matches = regex.matches(in: line, range: NSRange(location: 0, length: nsLine.length)).reversed()
                    let mutable = NSMutableString(string: line)
                    for m in matches where m.numberOfRanges >= 2 {
                        let uri = nsLine.substring(with: m.range(at: 1))
                        let newURI = resolveAndPreserve(uri, forceCustomSchemeForPlaylist: true)
                        mutable.replaceCharacters(in: m.range(at: 1), with: newURI)
                    }
                    updatedLine = mutable as String
                }
                rewritten.append(updatedLine)
            } else {
                rewritten.append(resolveAndPreserve(trimmed, forceCustomSchemeForPlaylist: true))
            }
        }
        return rewritten.joined(separator: "\n")
    }
}

final class HLSResourceLoaderDelegate: NSObject, AVAssetResourceLoaderDelegate {
    private let referer: String
    private let origin: String
    private let userAgent: String
    private let masterQuery: String?
    private let session: URLSession
    private var activeTasks: [AVAssetResourceLoadingRequest: URLSessionDataTask] = [:]
    private let lock = NSLock()

    init(referer: String, origin: String, userAgent: String, masterQuery: String?) {
        self.referer = referer
        self.origin = origin
        self.userAgent = userAgent
        self.masterQuery = masterQuery
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 20
        config.timeoutIntervalForResource = 30
        self.session = URLSession(configuration: config)
        super.init()
    }

    func resourceLoader(_ resourceLoader: AVAssetResourceLoader, shouldWaitForLoadingOfRequestedResource loadingRequest: AVAssetResourceLoadingRequest) -> Bool {
        guard let customURL = loadingRequest.request.url,
              let scheme = customURL.scheme?.lowercased(),
              scheme == HLSPlaylistRewriter.customHTTPScheme || scheme == HLSPlaylistRewriter.customHTTPSScheme,
              let realURL = HLSPlaylistRewriter.realURL(from: customURL) else {
            return false
        }

        var req = URLRequest(url: realURL)
        req.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        req.setValue(referer, forHTTPHeaderField: "Referer")
        req.setValue(origin, forHTTPHeaderField: "Origin")
        req.setValue("*/*", forHTTPHeaderField: "Accept")

        let task = session.dataTask(with: req) { [weak self] data, response, error in
            guard let self else { return }
            self.lock.lock()
            self.activeTasks.removeValue(forKey: loadingRequest)
            self.lock.unlock()

            if let error {
                loadingRequest.finishLoading(with: error)
                return
            }
            guard let data, let http = response as? HTTPURLResponse else {
                loadingRequest.finishLoading(with: URLError(.badServerResponse))
                return
            }
            if !(200...299).contains(http.statusCode) {
                loadingRequest.finishLoading(with: NSError(domain: "IdlixHLS", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "HLS HTTP \(http.statusCode)"]))
                return
            }

            let finalURL = http.url ?? realURL
            let contentType = (http.value(forHTTPHeaderField: "Content-Type") ?? "").lowercased()
            let pathLower = finalURL.path.lowercased()
            let text = String(data: data, encoding: .utf8)
            let isPlaylist = pathLower.hasSuffix(".m3u8") || pathLower.hasSuffix(".m3u") || contentType.contains("mpegurl") || (text?.trimmingCharacters(in: .whitespacesAndNewlines).hasPrefix("#EXTM3U") == true)

            if isPlaylist, let text {
                let rewritten = HLSPlaylistRewriter.rewrite(playlist: text, finalURL: finalURL, masterQuery: self.masterQuery)
                let outData = Data(rewritten.utf8)
                loadingRequest.contentInformationRequest?.contentType = "application/vnd.apple.mpegurl"
                loadingRequest.contentInformationRequest?.contentLength = Int64(outData.count)
                loadingRequest.contentInformationRequest?.isByteRangeAccessSupported = false
                loadingRequest.dataRequest?.respond(with: outData)
                loadingRequest.finishLoading()
            } else {
                loadingRequest.contentInformationRequest?.contentType = contentType.isEmpty ? "application/octet-stream" : contentType
                loadingRequest.contentInformationRequest?.contentLength = Int64(data.count)
                loadingRequest.contentInformationRequest?.isByteRangeAccessSupported = true
                loadingRequest.dataRequest?.respond(with: data)
                loadingRequest.finishLoading()
            }
        }

        lock.lock()
        activeTasks[loadingRequest] = task
        lock.unlock()
        task.resume()
        return true
    }

    func resourceLoader(_ resourceLoader: AVAssetResourceLoader, didCancel loadingRequest: AVAssetResourceLoadingRequest) {
        lock.lock()
        let task = activeTasks.removeValue(forKey: loadingRequest)
        lock.unlock()
        task?.cancel()
    }
}

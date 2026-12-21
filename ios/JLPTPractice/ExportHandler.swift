import UIKit
import WebKit

// The site exports PDFs and word lists as temporary blob URLs. Older WebKit
// versions cannot pass those URLs to WKDownload. Use an isolated script world
// for download links only. Page scripts have no native messaging interface.
@MainActor
final class ExportHandler: NSObject, WKScriptMessageHandler {
    private weak var presenter: UIViewController?

    static func install(on webView: WKWebView, presenter: UIViewController) {
        let handler = ExportHandler()
        handler.presenter = presenter
        let controller = webView.configuration.userContentController
        controller.add(handler, contentWorld: .defaultClient, name: "saveExport")
        let source = """
        document.addEventListener("click", async event => {
            const link = event.target.closest?.("a[download]");
            if (!link || !link.href.startsWith("blob:" + location.origin + "/")) return;
            event.preventDefault();
            const channel = window.webkit.messageHandlers.saveExport;
            try {
                const name = link.download;
                const blob = await (await fetch(link.href)).blob();
                if (blob.size > 24 * 1024 * 1024) throw new Error();
                const reader = new FileReader();
                reader.onload = () => channel.postMessage({ name, base64: reader.result.split(",")[1] });
                reader.onerror = () => channel.postMessage({});
                reader.readAsDataURL(blob);
            } catch {
                channel.postMessage({});
            }
        }, true);
        """
        controller.addUserScript(WKUserScript(source: source, injectionTime: .atDocumentStart,
                                               forMainFrameOnly: true, in: .defaultClient))
    }

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let presenter, presenter.view.window != nil, presenter.presentedViewController == nil,
              message.frameInfo.isMainFrame, PracticeSite.contains(message.frameInfo.request.url),
              PracticeSite.contains(message.webView?.url) else { return }
        guard let item = message.body as? [String: String], let name = item["name"],
              name.range(of: #"\A[A-Za-z0-9_-]{1,120}\.(?:pdf|xlsx|csv|txt|tsv|json)\z"#, options: .regularExpression) != nil,
              let encoded = item["base64"], encoded.utf8.count <= 32 * 1024 * 1024,
              let data = Data(base64Encoded: encoded) else {
            return showError(on: presenter)
        }

        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
        let file = folder.appendingPathComponent(name)
        do {
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: false)
            try data.write(to: file, options: [.atomic, .completeFileProtection])
        } catch {
            try? FileManager.default.removeItem(at: folder)
            return showError(on: presenter)
        }

        let share = UIActivityViewController(activityItems: [file], applicationActivities: nil)
        if let popover = share.popoverPresentationController {
            let bounds = presenter.view.bounds
            popover.sourceView = presenter.view
            popover.sourceRect = CGRect(x: bounds.midX, y: bounds.midY, width: 1, height: 1)
            popover.permittedArrowDirections = []
        }
        share.completionWithItemsHandler = { _, _, _, _ in try? FileManager.default.removeItem(at: folder) }
        presenter.present(share, animated: true)
    }

    private func showError(on presenter: UIViewController) {
        let alert = UIAlertController(title: "JLPT Practice", message: String(localized: "exportError"), preferredStyle: .alert)
        alert.addAction(UIAlertAction(title: String(localized: "ok"), style: .default))
        presenter.present(alert, animated: true)
    }
}

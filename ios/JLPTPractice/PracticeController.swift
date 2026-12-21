import UIKit
import WebKit

enum PracticeSite {
    static let home = URL(string: "https://new-jlpt-pratice.applicat.cloud/")!

    static func contains(_ url: URL?) -> Bool {
        guard let url else { return false }
        return url.scheme?.lowercased() == "https" && url.host?.lowercased() == home.host
            && (url.port ?? 443) == 443 && url.user == nil && url.password == nil
    }
}

final class PracticeController: UIViewController {
    private let webView: WKWebView
    private let spinner = UIActivityIndicatorView(style: .large)
    private let errorPanel = UIStackView()
    private var retryURL: URL

    init(url: URL = PracticeSite.home) {
        retryURL = url
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .default()
        configuration.allowsInlineMediaPlayback = true
        configuration.mediaTypesRequiringUserActionForPlayback = []
        configuration.applicationNameForUserAgent = "JLPTPractice/1.0"
        webView = WKWebView(frame: .zero, configuration: configuration)
        super.init(nibName: nil, bundle: nil)
        ExportHandler.install(on: webView, presenter: self)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError() }

    override func viewDidLoad() {
        super.viewDidLoad()
        title = "JLPT Practice"
        view.backgroundColor = .systemBackground
        if navigationController != nil {
            navigationItem.rightBarButtonItem = UIBarButtonItem(
                barButtonSystemItem: .close, target: self, action: #selector(closeSheet)
            )
        }

        webView.uiDelegate = self
        webView.navigationDelegate = self
        webView.allowsBackForwardNavigationGestures = true
        webView.scrollView.contentInsetAdjustmentBehavior = .never
        webView.isOpaque = false
        webView.backgroundColor = .systemBackground
        configureErrorPanel()
        spinner.hidesWhenStopped = true
        spinner.accessibilityLabel = String(localized: "loading")
        for item in [webView, errorPanel, spinner] as [UIView] {
            item.translatesAutoresizingMaskIntoConstraints = false
            view.addSubview(item)
        }
        let safe = view.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            webView.leadingAnchor.constraint(equalTo: safe.leadingAnchor),
            webView.trailingAnchor.constraint(equalTo: safe.trailingAnchor),
            webView.topAnchor.constraint(equalTo: safe.topAnchor),
            webView.bottomAnchor.constraint(equalTo: safe.bottomAnchor),
            spinner.centerXAnchor.constraint(equalTo: safe.centerXAnchor),
            spinner.centerYAnchor.constraint(equalTo: safe.centerYAnchor),
            errorPanel.centerXAnchor.constraint(equalTo: safe.centerXAnchor),
            errorPanel.centerYAnchor.constraint(equalTo: safe.centerYAnchor),
            errorPanel.widthAnchor.constraint(lessThanOrEqualTo: safe.widthAnchor, constant: -40)
        ])
        retry()
    }

    private func configureErrorPanel() {
        let symbol = UIImageView(image: UIImage(systemName: "wifi.exclamationmark"))
        symbol.preferredSymbolConfiguration = .init(pointSize: 30, weight: .medium)
        symbol.tintColor = .secondaryLabel
        let message = UILabel()
        message.numberOfLines = 0
        message.textAlignment = .center
        message.font = .preferredFont(forTextStyle: .body)
        message.adjustsFontForContentSizeCategory = true
        message.text = String(localized: "unavailable")

        let reload = UIButton(configuration: .filled())
        reload.setTitle(String(localized: "retry"), for: .normal)
        reload.addTarget(self, action: #selector(retry), for: .touchUpInside)
        let home = UIButton(configuration: .plain())
        home.setTitle(String(localized: "home"), for: .normal)
        home.addTarget(self, action: #selector(goHome), for: .touchUpInside)
        let buttons = UIStackView(arrangedSubviews: [reload, home])
        buttons.spacing = 12
        buttons.heightAnchor.constraint(greaterThanOrEqualToConstant: 44).isActive = true
        errorPanel.axis = .vertical
        errorPanel.spacing = 18
        errorPanel.alignment = .center
        [symbol, message, buttons].forEach(errorPanel.addArrangedSubview)
    }

    @objc private func closeSheet() { dismiss(animated: true) }

    @objc private func goHome() {
        retryURL = PracticeSite.home
        retry()
    }

    @objc private func retry() {
        errorPanel.isHidden = true
        webView.isHidden = false
        spinner.startAnimating()
        webView.load(URLRequest(url: retryURL))
    }

    private func showFailure(_ error: Error? = nil) {
        if let error {
            let failure = error as NSError
            if failure.domain == NSURLErrorDomain && failure.code == NSURLErrorCancelled { return }
            if let url = failure.userInfo[NSURLErrorFailingURLErrorKey] as? URL, PracticeSite.contains(url) {
                retryURL = url
            }
        }
        spinner.stopAnimating()
        webView.isHidden = true
        errorPanel.isHidden = false
        UIAccessibility.post(notification: .screenChanged, argument: errorPanel)
    }
}

extension PracticeController: WKNavigationDelegate {
    func webView(
        _ webView: WKWebView, decidePolicyFor action: WKNavigationAction,
        decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
    ) {
        guard let url = action.request.url else { return decisionHandler(.cancel) }
        if !PracticeSite.contains(url) {
            decisionHandler(.cancel)
            // Resources such as the R2 audio stream are subresources, not document navigations.
            if action.navigationType == .linkActivated, action.sourceFrame.isMainFrame,
               ["https", "http", "mailto"].contains(url.scheme?.lowercased() ?? "") {
                UIApplication.shared.open(url)
            }
            return
        }
        if action.targetFrame == nil {
            decisionHandler(.cancel)
            guard action.sourceFrame.isMainFrame, presentedViewController == nil else { return }
            let sheet = UINavigationController(rootViewController: PracticeController(url: url))
            sheet.modalPresentationStyle = .pageSheet
            present(sheet, animated: true)
            return
        }
        if action.targetFrame?.isMainFrame == true { retryURL = url }
        decisionHandler(.allow)
    }

    func webView(
        _ webView: WKWebView, decidePolicyFor response: WKNavigationResponse,
        decisionHandler: @escaping (WKNavigationResponsePolicy) -> Void
    ) {
        guard response.isForMainFrame else { return decisionHandler(.allow) }
        let status = (response.response as? HTTPURLResponse)?.statusCode ?? 0
        guard PracticeSite.contains(response.response.url), response.canShowMIMEType, status < 400 else {
            decisionHandler(.cancel)
            showFailure()
            return
        }
        decisionHandler(.allow)
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        spinner.stopAnimating()
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        showFailure(error)
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        showFailure(error)
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        if let url = webView.url, PracticeSite.contains(url) { retryURL = url }
        showFailure()
    }
}

extension PracticeController: WKUIDelegate {
    private func dialog(_ message: String, in frame: WKFrameInfo) -> UIAlertController? {
        guard frame.isMainFrame, PracticeSite.contains(webView.url),
              view.window != nil, presentedViewController == nil else { return nil }
        return UIAlertController(title: title, message: message, preferredStyle: .alert)
    }

    func webView(
        _ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String, initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping () -> Void
    ) {
        guard let alert = dialog(message, in: frame) else { return completionHandler() }
        alert.addAction(UIAlertAction(title: String(localized: "ok"), style: .default) { _ in completionHandler() })
        present(alert, animated: true)
    }

    func webView(
        _ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String, initiatedByFrame frame: WKFrameInfo,
        completionHandler: @escaping (Bool) -> Void
    ) {
        guard let alert = dialog(message, in: frame) else { return completionHandler(false) }
        alert.addAction(UIAlertAction(title: String(localized: "cancel"), style: .cancel) { _ in completionHandler(false) })
        alert.addAction(UIAlertAction(title: String(localized: "ok"), style: .default) { _ in completionHandler(true) })
        present(alert, animated: true)
    }

    func webView(
        _ webView: WKWebView, runJavaScriptTextInputPanelWithPrompt prompt: String, defaultText: String?,
        initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (String?) -> Void
    ) {
        guard let alert = dialog(prompt, in: frame) else { return completionHandler(nil) }
        alert.addTextField { $0.text = defaultText }
        alert.addAction(UIAlertAction(title: String(localized: "cancel"), style: .cancel) { _ in completionHandler(nil) })
        alert.addAction(UIAlertAction(title: String(localized: "ok"), style: .default) { [weak alert] _ in
            completionHandler(alert?.textFields?.first?.text)
        })
        present(alert, animated: true)
    }
}

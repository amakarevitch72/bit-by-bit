import SwiftUI
import BitByBit

private struct GameView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

@main
struct BitByBitApp: App {
    var body: some Scene {
        WindowGroup {
            // Shared Compose content applies safeDrawingPadding.
            GameView().ignoresSafeArea().preferredColorScheme(.dark)
        }
    }
}

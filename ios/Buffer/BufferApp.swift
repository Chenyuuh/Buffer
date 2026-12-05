import SwiftUI
import SwiftData

@main
struct BufferApp: App {
    @StateObject private var settings = AppSettings()

    private let container: ModelContainer

    init() {
        let schema = Schema([
            Tag.self,
            ExactEvent.self,
            FuzzyEvent.self,
            ActivityLog.self,
            TodoItem.self,
            PomodoroSession.self,
            Habit.self,
            HabitCheckIn.self
        ])
        let configuration = ModelConfiguration(schema: schema, isStoredInMemoryOnly: false)
        do {
            container = try ModelContainer(for: schema, configurations: [configuration])
        } catch {
            fatalError("ModelContainer 创建失败：\(error)")
        }
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(settings)
                .preferredColorScheme(settings.preferredColorScheme)
                .environment(\.isBufferDark, settings.isDark)
        }
        .modelContainer(container)
    }
}

import SwiftUI
import SwiftData

// MARK: - 全局设置

enum ThemeMode: String, CaseIterable {
    case system = "SYSTEM"
    case light = "LIGHT"
    case dark = "DARK"

    var label: String {
        switch self {
        case .system: return "跟随系统"
        case .light: return "浅色"
        case .dark: return "深色"
        }
    }
}

@MainActor
final class AppSettings: ObservableObject {
    private let defaults = UserDefaults.standard

    @Published var themeMode: ThemeMode {
        didSet { defaults.set(themeMode.rawValue, forKey: Keys.themeMode) }
    }
    @Published var remindersEnabled: Bool {
        didSet { defaults.set(remindersEnabled, forKey: Keys.reminders) }
    }
    @Published var fuzzyNotifyEnabled: Bool {
        didSet { defaults.set(fuzzyNotifyEnabled, forKey: Keys.fuzzyNotify) }
    }
    @Published var homeExpandedByDefault: Bool {
        didSet { defaults.set(homeExpandedByDefault, forKey: Keys.homeExpanded) }
    }
    @Published var weekStartMonday: Bool {
        didSet { defaults.set(weekStartMonday, forKey: Keys.weekStart) }
    }
    @Published var dailyDigestEnabled: Bool {
        didSet { defaults.set(dailyDigestEnabled, forKey: Keys.digest) }
    }
    @Published var hasSeenOnboarding: Bool {
        didSet { defaults.set(hasSeenOnboarding, forKey: Keys.onboarding) }
    }

    // 专注（番茄钟）运行态
    @Published var focusEndAt: Double {
        didSet { defaults.set(focusEndAt, forKey: Keys.focusEndAt) }
    }
    @Published var focusTotalSeconds: Int {
        didSet { defaults.set(focusTotalSeconds, forKey: Keys.focusTotal) }
    }
    @Published var focusPrompt: String {
        didSet { defaults.set(focusPrompt, forKey: Keys.focusPrompt) }
    }

    enum Keys {
        static let themeMode = "theme_mode"
        static let reminders = "reminders_enabled"
        static let fuzzyNotify = "fuzzy_notify_enabled"
        static let homeExpanded = "home_expanded_by_default"
        static let weekStart = "week_start_monday"
        static let digest = "daily_digest_enabled"
        static let onboarding = "has_seen_onboarding"
        static let focusEndAt = "focus_end_at"
        static let focusTotal = "focus_total_seconds"
        static let focusPrompt = "focus_prompt"
    }

    init() {
        let raw = defaults.string(forKey: Keys.themeMode) ?? ThemeMode.system.rawValue
        themeMode = ThemeMode(rawValue: raw) ?? .system
        remindersEnabled = defaults.object(forKey: Keys.reminders) as? Bool ?? true
        fuzzyNotifyEnabled = defaults.object(forKey: Keys.fuzzyNotify) as? Bool ?? true
        homeExpandedByDefault = defaults.bool(forKey: Keys.homeExpanded)
        weekStartMonday = defaults.object(forKey: Keys.weekStart) as? Bool ?? true
        dailyDigestEnabled = defaults.object(forKey: Keys.digest) as? Bool ?? true
        hasSeenOnboarding = defaults.object(forKey: Keys.onboarding) as? Bool ?? false
        focusEndAt = defaults.double(forKey: Keys.focusEndAt)
        focusTotalSeconds = defaults.integer(forKey: Keys.focusTotal)
        focusPrompt = defaults.string(forKey: Keys.focusPrompt) ?? ""
    }

    var preferredColorScheme: ColorScheme? {
        switch themeMode {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }

    var isDark: Bool {
        switch themeMode {
        case .dark: return true
        case .light: return false
        case .system: return UITraitCollection.current.userInterfaceStyle == .dark
        }
    }

    func startFocus(minutes: Int, prompt: String) {
        focusTotalSeconds = minutes * 60
        focusEndAt = Date().timeIntervalSince1970 + Double(minutes * 60)
        focusPrompt = prompt
    }

    func clearFocus() {
        focusEndAt = 0
        focusTotalSeconds = 0
        focusPrompt = ""
    }

    func remainingSeconds(now: Date = Date()) -> Int {
        guard focusEndAt > 0 else { return 0 }
        return max(Int(focusEndAt - now.timeIntervalSince1970), 0)
    }
}

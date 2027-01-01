import SwiftUI
import Combine
import UIKit
import Shared
import WebRTC

private func familyPresenceText(_ member: FamilyMemberRow?, available: Bool) -> String {
    FamilyLastSeenPolicy().shortLabel(presence: member?.presence ?? "unknown", lastSeenAt: member?.lastSeenAt ?? 0,
        now: Int64(Date().timeIntervalSince1970 * 1000), available: available)
}

private func familyColor(_ argb: Int32) -> Color {
    let value = UInt32(bitPattern: argb)
    return Color(red: Double((value >> 16) & 255) / 255, green: Double((value >> 8) & 255) / 255,
                 blue: Double(value & 255) / 255)
}

final class FamilyAppearance: ObservableObject {
    static let shared = FamilyAppearance()
    let objectWillChange = ObservableObjectPublisher()
    private var observers: [NSObjectProtocol] = []
    private var cached: [Bool: FamilyColors] = [:]
    private var refreshPending = false
    private init() {
        for name in [UserDefaults.didChangeNotification, Notification.Name("familyThemeSettingsChanged")] {
            observers.append(NotificationCenter.default.addObserver(forName: name, object: nil, queue: .main) { [weak self] _ in
                guard let self else { return }
                self.cached.removeAll()
                // Defaults can change during onAppear. Publish once after SwiftUI's update.
                guard !self.refreshPending else { return }
                self.refreshPending = true
                DispatchQueue.main.async {
                    self.refreshPending = false
                    self.objectWillChange.send()
                }
            })
        }
    }
    func palette(dark: Bool) -> FamilyColors {
        if let value = cached[dark] { return value }
        let value = FamilyColors(dark: dark)
        cached[dark] = value
        return value
    }
}

struct FamilyColors {
    private let raw: FamilyThemePalette
    init(dark: Bool) { raw = FamilyThemePalette(dark: dark) }
    var desktopDark: Bool { raw.desktopDark }
    var canvas: [Color] {
        raw.canvasCount == 3 ? [familyColor(raw.canvasTop), familyColor(raw.canvasMiddle), familyColor(raw.canvasBottom)] :
            [familyColor(raw.canvasTop), familyColor(raw.canvasMiddle), familyColor(raw.canvasLower), familyColor(raw.canvasBottom)]
    }
    var canvasTop: Color { familyColor(raw.canvasTop) }
    var panel: Color { familyColor(raw.panel) }
    var field: Color { familyColor(raw.field) }
    var ink: Color { familyColor(raw.ink) }
    var muted: Color { familyColor(raw.muted) }
    var accent: Color { familyColor(raw.accent) }
    var header: Color { familyColor(raw.header) }
    var onHeader: Color { familyColor(raw.onHeader) }
    var lightIconsOnHeader: Bool { raw.lightIconsOnHeader }
    var brand: Color { familyColor(raw.brandHeader) }
    var onButton: Color { familyColor(raw.onButton) }
    var error: Color { familyColor(raw.error) }
    var onError: Color { familyColor(raw.onError) }
    var secondary: Color { familyColor(raw.secondaryContainer) }
    var onSecondary: Color { familyColor(raw.onSecondaryContainer) }
    var tertiary: Color { familyColor(raw.tertiaryContainer) }
    var onTertiary: Color { familyColor(raw.onTertiaryContainer) }
}

private enum FamilyNavigationSource: Hashable {
    case memberRow(String)
    case avatarStrip(String)
    case invitationAction(String)
}

struct FamilyView: View {
    private let onBackToApp: (() -> Void)?
    private let usesNativeTabBar: Bool

    init(onBackToApp: (() -> Void)? = nil, usesNativeTabBar: Bool = true) {
        self.onBackToApp = onBackToApp
        self.usesNativeTabBar = usesNativeTabBar
    }
    @ObservedObject private var store = FamilyStore.shared
    @ObservedObject private var appearance = FamilyAppearance.shared
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Namespace private var contactMotion
    @State private var chatSource: String?
    @State private var profileSource: FamilyNavigationSource?
    #if DEBUG
    @State private var account = FamilyEndpoint().iosTestAccount
    @State private var password = "12345678"
    #else
    @State private var account = ""
    @State private var password = ""
    #endif
    @State private var showGuideTip = false
    @State private var guideInviteFrame: CGRect = .zero
    @State private var invitation = ""
    @State private var search = ""
    private enum LoginField: Hashable { case account, password, confirmation }
    @FocusState private var loginFocus: LoginField?
    @State private var attempted = false
    @State private var passwordVisible = false
    @State private var creatingAccount = false
    @State private var confirmation = ""
    @State private var directory = false
    @State private var settings = false
    @State private var invitations = false
    @State private var inviting = false
    @State private var inbox = false
    @State private var removing: FamilyMemberRow?
    @State private var selected: FamilyMemberRow?
    @State private var pendingProfileAction: (() -> Void)?
    private var colors: FamilyColors { appearance.palette(dark: colorScheme == .dark) }
    // Keep the chat in the same view hierarchy while an iPad or Mac window
    // changes width. Popping a compact navigation destination clears its draft.
    private var usesInlineChat: Bool {
        UIDevice.current.userInterfaceIdiom == .pad || ProcessInfo.processInfo.isiOSAppOnMac
    }
    private var lightStatusIcons: Bool {
        store.signedIn && !(usesInlineChat && store.chatPeer != nil) ? colors.lightIconsOnHeader : colorScheme == .dark
    }
    private var family: [FamilyMemberRow] {
        store.members.filter { $0.status == "accepted" }.sorted { a, b in
            let first = store.conversations.first { $0.peer == a.jid }?.lastMessage?.createdAt ?? 0
            let second = store.conversations.first { $0.peer == b.jid }?.lastMessage?.createdAt ?? 0
            return first == second ? familyName(a.jid) < familyName(b.jid) : first > second
        }
    }
    private var requests: [FamilyMemberRow] { store.members.filter { $0.status != "accepted" } }
    private var canCall: Bool { store.serviceReady && store.call == nil }
    private var shown: [FamilyMemberRow] {
        (invitations ? requests : family).filter {
            search.isEmpty || $0.jid.localizedCaseInsensitiveContains(search) || familyName($0.jid).localizedCaseInsensitiveContains(search)
        }
    }
    var body: some View {
        GeometryReader { geometry in
            // Leave room for all five list controls and a full composer.
            let split = usesInlineChat && store.signedIn && geometry.size.width >= 680
            let listWidth = min(400, max(312, geometry.size.width * 0.34))
            HStack(spacing: 0) {
                if !store.signedIn {
                    landingPage
                } else if split || !usesInlineChat || store.chatPeer == nil {
                    familyList(compactHeight: usesInlineChat && geometry.size.height < 480)
                        .frame(width: split ? listWidth : nil)
                }
                if split { Divider() }
                if usesInlineChat && store.signedIn {
                    if let peer = store.chatPeer {
                        FamilyChatView(
                            inline: true,
                            obscured: inbox || settings || inviting || store.webPairing != nil || selected != nil || removing != nil,
                            onProfileAction: performProfileAction
                        )
                        .id(peer)
                    } else if split {
                        conversationPlaceholder
                    }
                }
            }
        }
        .navigationTitle(store.signedIn ? "" : "Family").navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(.hidden, for: .navigationBar)

        .toolbar(store.signedIn ? .hidden : .visible, for: .navigationBar)
        .toolbar(usesNativeTabBar && store.chatPeer == nil ? .visible : .hidden, for: .tabBar)
        .toolbar {
            if !store.signedIn {
                ToolbarItem(placement: .navigationBarLeading) { backToAppButton }
            }
        }
        .sheet(item: Binding(get: { store.webPairing }, set: { _ in store.dismissWebHelper() })) { pairing in
            FamilyCallAlertsSetup(pairing: pairing)
        }
        .navigationDestination(isPresented: Binding(
            get: { !usesInlineChat && store.chatPeer != nil },
            set: { if !usesInlineChat && !$0 { store.closeChat() } }
        )) {
            FamilyChatView(inline: false, obscured: false, onProfileAction: performProfileAction)
                .navigationMorph(
                    from: chatSource.map(FamilyNavigationSource.memberRow),
                    in: contactMotion, reduceMotion: reduceMotion
                )
        }
        .sheet(isPresented: $inbox) { notificationInbox }
        .sheet(isPresented: $settings) { familySettings }
        .onDisappear { showGuideTip = false }
        .onChange(of: store.call?.id) { _ in showGuideTip = false }
        .onAppear {
            UserDefaults.standard.set(true, forKey: "deenly_guide_visited_FAMILY")
            showInviteGuideIfNeeded()
            suggestPeer(); NativeAppearanceBridge.shared.update(owner: 7, lightIcons: lightStatusIcons)
        }
        .onChange(of: lightStatusIcons) { lightIcons in NativeAppearanceBridge.shared.update(owner: 7, lightIcons: lightIcons) }
        .onChange(of: store.me) { _ in suggestPeer() }
        .onChange(of: store.signedIn) { connected in
            if connected {
                password = ""
                confirmation = ""
                creatingAccount = false
                passwordVisible = false
                attempted = false
            }
            showInviteGuideIfNeeded()
        }
        .sheet(isPresented: $inviting) { invitationSheet }
        .navigationDestination(isPresented: Binding(get: { selected != nil }, set: { if !$0 { selected = nil } })) {
            if let member = selected {
                contactProfile(member).toolbar(.hidden, for: .navigationBar)
                    .navigationMorph(from: profileSource, in: contactMotion, reduceMotion: reduceMotion)
                    .onDisappear { let action = pendingProfileAction; pendingProfileAction = nil; action?() }
            }
        }
        .confirmationDialog("Remove from family?", isPresented: Binding(
            get: { removing != nil }, set: { if !$0 { removing = nil } })) {
            if let member = removing { Button("Remove", role: .destructive) { store.removeMember(member.jid); removing = nil } }
        } message: { Text("Removing this member also deletes your shared chat history. You’ll need a new accepted invitation to connect again.") }
    }

    private func familyList(compactHeight: Bool) -> some View {
        VStack(spacing: 0) {
            contactHeader(compactHeight: compactHeight)
            GeometryReader { viewport in
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        contactList
                        if let message = store.pushRegistrationMessage {
                            Text(message).font(.system(size: 12)).foregroundStyle(colors.muted).padding(.horizontal, 24).padding(.vertical, 12)
                        }
                        if let message = store.message {
                            HStack(spacing: 10) {
                                Image(systemName: "info.circle").foregroundStyle(colors.accent)
                                Text(message).font(.system(size: 12)).foregroundStyle(colors.ink).frame(maxWidth: .infinity, alignment: .leading)
                                Button { store.message = nil } label: { Image(systemName: "xmark").frame(width: 36, height: 40) }
                                    .accessibilityLabel("Dismiss message").foregroundStyle(colors.muted)
                            }.padding(.leading, 14).background(colors.field, in: RoundedRectangle(cornerRadius: 16))
                                .padding(.horizontal, 24).padding(.vertical, 16)
                        }
                        Spacer(minLength: 32)
                    }
                    .padding(.top, 12).padding(.bottom, 100)
                    .frame(minHeight: viewport.size.height, alignment: .top)
                    .frame(maxWidth: .infinity).background(colors.panel)
                    .clipShape(FamilyTopCorners(radius: 32, topRight: 0))
                }
                .refreshable { store.refresh() }
            }
        }.background(colors.header.ignoresSafeArea())
        .overlay(alignment: .bottom) {
            if store.signedIn {
                FamilyFeatureBar(
                    directory: directory, unread: store.unreadCount,
                    contacts: { directory = true; invitations = false },
                    chats: { directory = false; invitations = false },
                    invite: { dismissInviteGuide(); inviting = true },
                    alerts: { inbox = true; store.acknowledgeNotifications() },
                    settings: { settings = true },
                    highlightInvite: false
                )
            }
        }
        .coordinateSpace(name: "familyGuide")
        .onPreferenceChange(FamilyGuideAnchorKey.self) { guideInviteFrame = $0 }
        .overlay {
            if showGuideTip && store.chatPeer == nil && store.call == nil && !guideInviteFrame.isEmpty {
                FamilyGuideOverlay(target: guideInviteFrame, colors: colors, onDismiss: dismissInviteGuide)
                    .transition(.opacity)
            }
        }
    }

    private var conversationPlaceholder: some View {
        VStack(spacing: 18) {
            FamilyLandingIllustration().frame(maxWidth: 280, maxHeight: 164).accessibilityHidden(true)
            Text("Family chats").font(.title2.weight(.semibold)).foregroundStyle(colors.ink)
            Text(family.isEmpty ? "Your conversations will appear here." : "Choose a chat to read and send messages.")
                .font(.body).foregroundStyle(colors.muted).multilineTextAlignment(.center)
        }
        .padding(24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(LinearGradient(colors: colors.canvas, startPoint: .top, endPoint: .bottom).ignoresSafeArea())
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("family-conversation-placeholder")
    }

    private func showInviteGuideIfNeeded() {
        let defaults = UserDefaults.standard
        let enabled = defaults.object(forKey: "deenly_guide_tips_enabled") == nil || defaults.bool(forKey: "deenly_guide_tips_enabled")
        showGuideTip = store.signedIn && store.call == nil && store.chatPeer == nil &&
            enabled && !defaults.bool(forKey: "deenly_walkthrough_v2_seen_FAMILY_INVITE")
    }

    private func dismissInviteGuide() {
        UserDefaults.standard.set(true, forKey: "deenly_walkthrough_v2_seen_FAMILY_INVITE")
        withAnimation(.easeInOut(duration: 0.3)) { showGuideTip = false }
    }

    private func contactHeader(compactHeight: Bool) -> some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                backToAppButton
                Text(directory ? "Contacts" : "Chats")
                    .font(.system(size: 24, weight: .medium))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentTransition(.opacity)
                    .animation(reduceMotion ? nil : .easeInOut(duration: 0.22), value: directory)
                Menu {
                    Button(requests.isEmpty ? "Invitations" : "Invitations · \(requests.count)") { invitations = true }
                    Button { store.requestWebHelper() } label: { Label("Temporary call alerts", systemImage: "bell.badge") }
                    Button { store.refresh() } label: { Label("Refresh family", systemImage: "arrow.clockwise") }
                    Button("Back to app") { leaveFamily() }
                    Button(role: .destructive) { store.disconnect() } label: { Label("Sign out", systemImage: "rectangle.portrait.and.arrow.right") }
                } label: { Image(systemName: "ellipsis")
                    .font(.system(size: 20, weight: .semibold)).frame(width: 32, height: 44) }.accessibilityLabel("Family menu")
            }.foregroundStyle(colors.onHeader).frame(height: 64).padding(.horizontal, 20).padding(.top, compactHeight ? 0 : 24)
            HStack(spacing: 10) {
                Image(systemName: "magnifyingglass").font(.system(size: 17, weight: .medium))
                    .foregroundStyle(colors.onHeader.opacity(0.7))
                TextField("", text: $search, prompt: Text("Search your family").foregroundColor(colors.onHeader.opacity(0.65)))
                    .font(.system(size: 14)).foregroundStyle(colors.onHeader).tint(colors.onHeader).autocorrectionDisabled().accessibilityLabel("Search family")
                if !search.isEmpty { Button { search = "" } label: { Image(systemName: "xmark").font(.system(size: 12)).foregroundStyle(colors.onHeader).frame(width: 30, height: 30) }.accessibilityLabel("Close search") }
            }.padding(.horizontal, 14).frame(height: 44).background(colors.onHeader.opacity(0.1), in: Capsule()).padding(.horizontal, 24).padding(.bottom, 18)
            if !compactHeight && !family.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(alignment: .top, spacing: 14) {
                        ForEach(family) { member in
                            let source = FamilyNavigationSource.avatarStrip(member.jid)
                            Button { showProfile(member, from: source) } label: {
                                FamilyContactAvatar(jid: member.jid, size: 44, online: store.serviceReady && member.presence == "online")
                                    .accessibilityElement(children: .ignore).accessibilityLabel("Contact details for \(familyName(member.jid))")
                                    .navigationMorphSource(source, in: contactMotion, reduceMotion: reduceMotion)
                            }
                        }
                    }.padding(.horizontal, 20).padding(.bottom, 24)
                }.buttonStyle(.plain)
            }
        }.background(colors.header)
    }
    private var contactList: some View {
        VStack(spacing: 0) {
            if invitations {
                HStack {
                    Text("Invitations").font(.system(size: 16, weight: .semibold)).foregroundStyle(colors.ink)
                    Spacer()
                    Button("Back to chats") { invitations = false }
                        .font(.system(size: 12)).foregroundStyle(colors.accent)
                }
                .frame(height: 44)
                .padding(.horizontal, 24)
                .transition(.opacity.combined(with: .scale(scale: 0.98, anchor: .top)))
            }
            if !store.serviceReady {
                HStack(spacing: 10) { ProgressView().controlSize(.small); Text("Connecting your family…").font(.system(size: 13)).foregroundStyle(colors.muted) }
                    .frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, 28).padding(.vertical, 16)
            }
            if store.serviceReady && shown.isEmpty { emptyState }
            LazyVStack(spacing: 0) {
                ForEach(shown) { member in
                    memberRow(member)
                    Rectangle().fill(colors.field).frame(height: 1).padding(.leading, 88).padding(.trailing, 24)
                }
            }
        }
        .animation(reduceMotion ? nil : .easeInOut(duration: 0.24), value: invitations)
    }

    private func memberRow(_ member: FamilyMemberRow) -> some View {
        let source = FamilyNavigationSource.memberRow(member.jid)
        return VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 14) {
                Button {
                    if member.status == "accepted" && !directory {
                        chatSource = member.jid
                        store.openChat(member.jid)
                    } else {
                        showProfile(member, from: source)
                    }
                } label: {
                    HStack(spacing: 14) {
                        FamilyContactAvatar(jid: member.jid, size: 46, online: member.status == "accepted" && store.serviceReady && member.presence == "online")
                            .navigationMorphSource(source, in: contactMotion, reduceMotion: reduceMotion)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(familyName(member.jid)).font(.system(size: 15, weight: .medium)).foregroundStyle(colors.ink).lineLimit(1)
                            let presence = store.signedIn && store.serviceReady ? member.presence : "unknown"
                            HStack(spacing: 6) {
                                Text((directory ? nil : store.conversations.first(where: { $0.peer == member.jid })?.lastMessage?.preview(me: store.me)) ?? (member.status == "incoming" ? "Invited you to join" : member.status == "outgoing" ? "Waiting for acceptance" : familyPresenceText(member, available: store.serviceReady)))
                                    .font(.system(size: 12)).foregroundStyle(colors.muted).lineLimit(1)
                            }
                        }.frame(maxWidth: .infinity, alignment: .leading)
                    }.contentShape(Rectangle())
                }.buttonStyle(.plain)
                if !directory, let summary = store.conversations.first(where: { $0.peer == member.jid }) {
                    VStack(alignment: .trailing, spacing: 6) {
                        if let last = summary.lastMessage {
                            Text(Date(timeIntervalSince1970: Double(last.createdAt) / 1000), style: .time).font(.system(size: 10)).foregroundStyle(colors.muted)
                        }
                        if summary.unread > 0 {
                            Text("\(min(99, summary.unread))")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundStyle(colors.onTertiary)
                                .lineLimit(1).fixedSize()
                                .padding(.horizontal, 9).padding(.vertical, 2)
                                .background(colors.tertiary, in: Capsule())
                                .accessibilityLabel("\(summary.unread) unread messages")
                        }
                    }
                }
                if directory && member.status == "accepted" {
                    Button { store.startCall(member.jid, video: false) } label: { Image(systemName: "phone.fill").foregroundStyle(colors.accent).frame(width: 44, height: 44) }
                        .disabled(!canCall).accessibilityLabel("Call \(familyName(member.jid))")
                }
                if member.status != "accepted" {
                    let actionSource = FamilyNavigationSource.invitationAction(member.jid)
                    Button { showProfile(member, from: actionSource) } label: {
                        Image(systemName: "chevron.right").font(.system(size: 13)).foregroundStyle(colors.muted).frame(width: 32, height: 44)
                    }
                    .navigationMorphSource(actionSource, in: contactMotion, reduceMotion: reduceMotion)
                    .accessibilityLabel("View invitation")
                }
            }.padding(.horizontal, 24).padding(.vertical, 12)
                .background(usesInlineChat && store.chatPeer == member.jid ? colors.accent.opacity(0.12) : Color.clear)
            if member.status == "incoming" {
                HStack(spacing: 14) {
                    Button("Accept") { store.acceptMember(member.jid) }.font(.system(size: 12, weight: .semibold))
                        .buttonStyle(.borderedProminent).tint(colors.accent).disabled(!store.serviceReady)
                    Button("Decline") { removing = member }.font(.system(size: 12)).foregroundStyle(colors.muted)
                }.padding(.leading, 88).padding(.bottom, 14)
            }
        }
    }
    private var familySettings: some View {
        NavigationStack {
            List {
                Section("Family account") { Text(store.me).textSelection(.enabled) }
                Button("Invitations") { settings = false; invitations = true }
                Section("Incoming calls") {
                    VStack(alignment: .leading, spacing: 8) {
                        Label("Call alerts while Deenly is closed", systemImage: "bell.badge")
                            .font(.subheadline.weight(.medium))
                        Text(backgroundCallStatus).font(.footnote).foregroundStyle(colors.muted)
                            .accessibilityIdentifier("family-background-call-status")
                    }.padding(.vertical, 4)
                    Button("Temporary call alerts") { settings = false; store.requestWebHelper() }
                }
                Button("Refresh family") { settings = false; store.refresh() }
                Button("Back to app") { settings = false; leaveFamily() }
                Button("Sign out", role: .destructive) { settings = false; store.disconnect() }
                Section {
                    Link("Family icons from Flaticon", destination: URL(string: "https://www.flaticon.com/")!)
                } footer: {
                    Text("Chat by Pixel perfect, Group by Magnific, and Settings by srip.")
                }
            }.navigationTitle("Family settings").navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { settings = false } } }
        }.tint(colors.accent).presentationDetents([.medium, .large])
    }
    private var backgroundCallStatus: String {
        if !FamilySystemCalls.shared.enabled {
            return "This build receives calls while Deenly is open. Set up temporary call alerts to be notified while it is closed."
        }
        if store.backgroundCallsRegistered {
            return "This device is registered for native call alerts. Delivery also depends on the server, network and system settings."
        }
        if let message = store.pushRegistrationMessage { return message }
        return store.serviceReady ? "Waiting for native call-alert registration. You can use temporary call alerts while waiting." : "Connect to Family to register this device for call alerts."
    }

    private var notificationInbox: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(spacing: 0) {
                    if store.notifications.isEmpty { Text("You’re all caught up.").foregroundStyle(colors.muted).padding(32) }
                    ForEach(store.notifications) { notice in
                        Button {
                            inbox = false
                            if notice.kind == "invitation" { invitations = true }
                            else if notice.kind == "message" || notice.kind == "missed_call" {
                                chatSource = nil
                                store.openChat(notice.peer)
                            } else if let member = store.members.first(where: { $0.jid == notice.peer }) {
                                showProfile(member)
                            }
                        } label: {
                            HStack(spacing: 12) {
                                FamilyContactAvatar(jid: notice.peer, size: 44)
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(familyName(notice.peer)).font(.system(size: 15, weight: .medium)).foregroundStyle(colors.ink)
                                    Text(notice.kind == "invitation" ? "Invited you to join their family" : notice.kind == "missed_call" ? "Missed call" : "\(notice.count) unread messages")
                                        .font(.system(size: 12)).foregroundStyle(colors.muted)
                                }.frame(maxWidth: .infinity, alignment: .leading)
                                Text(Date(timeIntervalSince1970: Double(notice.createdAt) / 1000), style: .time).font(.system(size: 10)).foregroundStyle(colors.muted)
                            }.padding(.vertical, 16).padding(.horizontal, 24)
                        }.buttonStyle(.plain)
                    }
                }
            }.background(colors.panel).navigationTitle("Family notifications").navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { inbox = false } } }
        }.tint(colors.accent)
    }
    private var emptyState: some View {
        VStack(spacing: 12) {
            Image(systemName: !search.isEmpty ? "magnifyingglass" : invitations ? "envelope.open" : "person.badge.plus")
                .font(.system(size: 28)).foregroundStyle(colors.accent).frame(width: 72, height: 72).background(colors.field, in: Circle())
            Text(search.isEmpty ? (invitations ? "All caught up" : "Make room for your people") : "No matches yet")
                .font(.system(size: 18, weight: .semibold)).foregroundStyle(colors.ink)
            Text(search.isEmpty ? (invitations ? "New family invitations will appear here." : "Invite someone close. Once they accept, you can call each other anytime.") : "Try another name or account.")
                .font(.system(size: 13)).foregroundStyle(colors.muted).multilineTextAlignment(.center).lineSpacing(4)
            if search.isEmpty && !invitations {
                Button { inviting = true } label: {
                    Label("Invite family", systemImage: "person.badge.plus")
                }
                .buttonStyle(.borderedProminent)
                .tint(colors.accent)
            }
        }.padding(.horizontal, 32).padding(.vertical, 40)
    }
    private var landingPage: some View {
        GeometryReader { geo in
            let wide = geo.size.width >= 720
            let compact = geo.size.height < 610
            let clearance: CGFloat = usesNativeTabBar || usesInlineChat ? 0 : 84
            let imageHeight = min(224, geo.size.width * 0.56, max(100, (geo.size.height - clearance) * 0.29))
            ScrollView {
                Group {
                    if wide {
                        HStack(spacing: 36) {
                            welcome(height: min(270, geo.size.width * 0.30) * (creatingAccount ? 0.9 : 1))
                            loginFields.padding(28)
                                .frame(maxWidth: 520)
                                .background(colors.panel, in: RoundedRectangle(cornerRadius: 32))
                                .shadow(color: .black.opacity(0.08), radius: 20, y: 6)
                        }
                        .frame(maxWidth: 1120)
                    } else {
                        VStack(spacing: compact || creatingAccount ? 14 : 24) {
                            welcome(height: creatingAccount ? min(112, imageHeight) : imageHeight)
                            loginFields
                        }
                        .frame(maxWidth: 440)
                    }
                }
                .padding(.horizontal, wide ? 36 : 24)
                .padding(.vertical, compact ? 8 : 18)
                .frame(maxWidth: .infinity, minHeight: max(0, geo.size.height - clearance))
            }
            .scrollDismissesKeyboard(.interactively)
            .padding(.bottom, clearance)
        }
        .background {
            LinearGradient(colors: [colors.header.opacity(0.52), .clear], startPoint: .top, endPoint: .bottom)
                .background(colors.panel).ignoresSafeArea()
        }
    }

    private var accountMotion: Animation? {
        reduceMotion ? nil : .timingCurve(0.4, 0, 0.2, 1, duration: 0.42)
    }

    private var registrationTransition: AnyTransition {
        guard !reduceMotion else { return .identity }
        return .asymmetric(
            insertion: .opacity.combined(with: .offset(y: -6)).animation(.easeOut(duration: 0.175).delay(0.19)),
            removal: .opacity.animation(.easeIn(duration: 0.13))
        )
    }

    private func accountCaption<Content: View>(@ViewBuilder content: () -> Content) -> some View {
        let offset: CGFloat = creatingAccount ? 6 : -6
        return content()
            .id(creatingAccount)
            .transition(reduceMotion ? .identity : .asymmetric(
                insertion: .opacity.combined(with: .offset(y: offset)).animation(.easeOut(duration: 0.18).delay(0.095)),
                removal: .opacity.combined(with: .offset(y: offset)).animation(.easeIn(duration: 0.115))
            ))
    }

    private func welcomeBadge(_ symbol: String, ink: Color, background: Color, unit: CGFloat) -> some View {
        Image(systemName: symbol)
            .font(.system(size: 21 * unit, weight: .medium))
            .foregroundStyle(ink)
            .frame(width: 56 * unit, height: 56 * unit)
            .background(background, in: Circle())
            .overlay(Circle().strokeBorder(colors.header, lineWidth: 4 * unit))
    }

    private func welcome(height: CGFloat) -> some View {
        VStack(spacing: 6) {
            // Keep the same house, badge spacing and proportions as the Android artwork.
            GeometryReader { bounds in
                let unit = min(height / 184, bounds.size.width / 320)
                HStack(spacing: 14 * unit) {
                    welcomeBadge("phone", ink: colors.onSecondary, background: colors.secondary, unit: unit)
                        .offset(y: -12 * unit)
                    Image("topic_family_marriage").resizable().scaledToFit()
                        .frame(width: 176 * unit, height: 176 * unit)
                    welcomeBadge("video", ink: colors.onTertiary, background: colors.tertiary, unit: unit)
                        .offset(y: -36 * unit)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .frame(height: height)
            .accessibilityHidden(true)
            .padding(.bottom, 6)
            accountCaption {
                VStack(spacing: 6) {
                    Text(creatingAccount ? "Join Family" : "Keep family close")
                        .font(.title.bold()).foregroundStyle(colors.ink).accessibilityAddTraits(.isHeader)
                    Text(creatingAccount ? "Create an account to message and call your mahram family."
                         : "Send messages and make voice or video calls with your mahram family.")
                        .font(.subheadline).foregroundStyle(colors.muted).lineSpacing(2).frame(maxWidth: 305)
                }
            }
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)
    }

    private var missingCredential: String? {
        if account.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return creatingAccount ? "Choose a username." : "Enter your Family account."
        }
        if password.isEmpty { return "Enter your password." }
        if creatingAccount && confirmation.isEmpty { return "Confirm your password." }
        return nil
    }

    private func submitAccount() {
        guard !store.busy else { return }
        attempted = missingCredential != nil
        guard !attempted else { return }
        loginFocus = nil
        passwordVisible = false
        if creatingAccount { store.signUp(account, password: password, confirmation: confirmation) }
        else { store.login(account, password: password); password = "" }
    }

    private func loginField(_ field: LoginField, _ title: String, _ value: Binding<String>) -> some View {
        let focused = loginFocus == field
        let isAccount = field == .account
        return HStack(spacing: 12) {
            Image(systemName: isAccount ? "person" : "lock")
                .foregroundStyle(colors.muted).frame(width: 20)
            Group {
                if isAccount || passwordVisible {
                    TextField(title, text: value)
                } else {
                    SecureField(title, text: value)
                }
            }
            .focused($loginFocus, equals: field)
            .textInputAutocapitalization(.never).autocorrectionDisabled()
            .textContentType(isAccount ? .username : creatingAccount ? .newPassword : .password)
            .keyboardType(isAccount ? .emailAddress : .default)
            .submitLabel(isAccount || (field == .password && creatingAccount) ? .next : .done)
            .onSubmit {
                if isAccount { loginFocus = .password }
                else if field == .password && creatingAccount { loginFocus = .confirmation }
                else { submitAccount() }
            }
            if field == .password {
                Button { passwordVisible.toggle() } label: {
                    Image(systemName: passwordVisible ? "eye.slash" : "eye")
                        .foregroundStyle(colors.muted).frame(width: 44, height: 44)
                }
                .accessibilityLabel(passwordVisible ? "Hide password" : "Show password")
            }
        }
        .font(.body).foregroundStyle(colors.ink)
        .padding(.leading, 16).padding(.trailing, field == .password ? 6 : 16)
        .frame(minHeight: 56)
        .background(colors.panel, in: RoundedRectangle(cornerRadius: 17))
        .overlay(RoundedRectangle(cornerRadius: 17)
            .stroke(focused ? colors.accent : colors.muted.opacity(0.30), lineWidth: focused ? 2 : 1))
    }

    private var loginFields: some View {
        VStack(spacing: 12) {
            loginField(.account, creatingAccount ? "Choose a username" : "Family account", $account)
            if creatingAccount {
                Text("Use 3–32 letters, numbers, dots, underscores or hyphens. Your account ends in @\(FamilyStore.domain).")
                    .font(.footnote).foregroundStyle(colors.muted).frame(maxWidth: .infinity, alignment: .leading)
                    .transition(registrationTransition)
            }
            loginField(.password, "Password", $password)
            if creatingAccount {
                Text("Use 8–128 characters.").font(.footnote).foregroundStyle(colors.muted)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .transition(registrationTransition)
                loginField(.confirmation, "Confirm password", $confirmation)
                    .transition(registrationTransition)
            }
            if let message = (attempted ? missingCredential : store.message) {
                HStack {
                    Text(message).font(.footnote).foregroundStyle(colors.error).frame(maxWidth: .infinity, alignment: .leading)
                    Button { attempted = false; store.message = nil } label: {
                        Image(systemName: "xmark").frame(width: 44, height: 44).foregroundStyle(colors.muted)
                    }.accessibilityLabel("Dismiss message")
                }.padding(.leading, 12).background(colors.error.opacity(0.09), in: RoundedRectangle(cornerRadius: 14))
            }
            Button(action: submitAccount) {
                ZStack {
                    if store.busy {
                        ProgressView().tint(colors.onButton)
                            .accessibilityLabel(creatingAccount ? "Creating account" : "Signing in")
                    } else {
                        accountCaption {
                            HStack(spacing: 10) {
                                Text(creatingAccount ? "Create account" : "Sign in").font(.body.weight(.semibold))
                                Image(systemName: "arrow.forward").accessibilityHidden(true)
                            }
                        }
                    }
                }
                .foregroundStyle(colors.onButton).frame(maxWidth: .infinity, minHeight: 54)
                .background(colors.accent, in: RoundedRectangle(cornerRadius: creatingAccount ? 27 : 18))
            }.buttonStyle(.plain).disabled(store.busy).padding(.top, 6)
            Button {
                loginFocus = nil
                withTransaction(Transaction(animation: nil)) {
                    account = ""
                    password = ""
                    confirmation = ""
                    passwordVisible = false
                    attempted = false
                    store.message = nil
                }
                withAnimation(accountMotion) { creatingAccount.toggle() }
            } label: {
                accountCaption {
                    (Text(creatingAccount ? "Already have an account? " : "New to Family? ").foregroundColor(colors.muted)
                        + Text(creatingAccount ? "Sign in" : "Create an account").bold().foregroundColor(colors.accent))
                        .font(.subheadline).frame(minHeight: 44)
                }
            }.disabled(store.busy)
            Label("Only people you invite and accept", systemImage: "checkmark.shield")
                .font(.footnote).foregroundStyle(colors.muted).multilineTextAlignment(.center)
        }
    }

    private func accountField(_ value: Binding<String>, title: String, symbol: String) -> some View {
        HStack(spacing: 12) {
            Image(systemName: symbol).foregroundStyle(colors.muted).frame(width: 20)
            TextField(title, text: value).font(.system(size: 14)).foregroundStyle(colors.ink)
                .textInputAutocapitalization(.never).autocorrectionDisabled().keyboardType(.emailAddress)
        }.padding(16).background(colors.field, in: RoundedRectangle(cornerRadius: 16))
    }
    private var invitationSheet: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 18) {
                Text("Invite a mahram family member. You can message and call after they accept.")
                    .font(.system(size: 14)).foregroundStyle(colors.muted).lineSpacing(4)
                accountField($invitation, title: "Family account", symbol: "person")
                Button { store.invite(invitation); invitation = ""; inviting = false; invitations = true } label: {
                    Text("Send invitation").font(.system(size: 15, weight: .semibold)).foregroundStyle(colors.onButton)
                        .frame(maxWidth: .infinity).frame(height: 54).background(colors.accent, in: RoundedRectangle(cornerRadius: 18))
                }.buttonStyle(.plain).disabled(!store.serviceReady || invitation.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                Spacer(minLength: 0)
            }.padding(24).background(colors.panel)
                .navigationTitle("Invite family").navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: .confirmationAction) { Button { inviting = false } label: { Image(systemName: "xmark").foregroundStyle(colors.muted) }.accessibilityLabel("Close invitation") } }
        }.presentationDetents([.height(380), .large]).presentationDragIndicator(.visible)
    }
    private func showProfile(_ member: FamilyMemberRow, from source: FamilyNavigationSource? = nil) {
        profileSource = source
        selected = member
    }

    private func contactProfile(_ member: FamilyMemberRow) -> some View {
        FamilyContactProfileView(jid: member.jid, onBack: { selected = nil }) { action, current in
            pendingProfileAction = { performProfileAction(action, member: current) }
            selected = nil
        }
    }

    private func performProfileAction(_ action: FamilyProfileAction, member: FamilyMemberRow) {
        switch action {
        case .voice: store.startCall(member.jid, video: false)
        case .video: store.startCall(member.jid, video: true)
        case .message:
            if store.chatPeer != member.jid {
                chatSource = nil
                store.openChat(member.jid)
            }
        case .accept: store.acceptMember(member.jid)
        case .remove: store.closeChat(); removing = member
        case .contacts: store.closeChat(); directory = true
        case .invite: store.closeChat(); inviting = true
        case .alerts: store.closeChat(); inbox = true; store.acknowledgeNotifications()
        case .settings: store.closeChat(); settings = true
        }
    }

    private var backToAppButton: some View {
        Button { leaveFamily() } label: {
            Image(systemName: "arrow.backward")
                .font(.system(size: 20, weight: .medium))
                .foregroundStyle(store.signedIn ? colors.onHeader : colors.ink)
                .frame(width: 44, height: 44)
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Back to app")
        .accessibilityIdentifier("family-back-to-app")
    }

    private func leaveFamily() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
        if let onBackToApp { onBackToApp() } else { dismiss() }
    }

    private func suggestPeer() {
        #if DEBUG
        if invitation.isEmpty { invitation = FamilyEndpoint().testPeer(input: store.me) }
        #endif
    }
}

private enum FamilyProfileAction {
    case voice, video, message, accept, remove, contacts, invite, alerts, settings
}

/// The directory and chat use the same live member profile and actions.
private struct FamilyContactProfileView: View {
    let jid: String
    let onBack: () -> Void
    let onAction: (FamilyProfileAction, FamilyMemberRow) -> Void
    @ObservedObject private var store = FamilyStore.shared
    @ObservedObject private var appearance = FamilyAppearance.shared
    @Environment(\.colorScheme) private var colorScheme
    private var colors: FamilyColors { appearance.palette(dark: colorScheme == .dark) }
    private var canCall: Bool { store.serviceReady && store.call == nil }

    var body: some View {
        Group {
            if let member = store.members.first(where: { $0.jid == jid }) {
                GeometryReader { geometry in
                ScrollView {
                    VStack(spacing: 0) {
                        ZStack(alignment: .bottomLeading) {
                            LinearGradient(colors: [colors.brand, colors.accent.opacity(0.5), colors.brand], startPoint: .topLeading, endPoint: .bottomTrailing).background(colors.brand)
                            FamilyContactAvatar(jid: member.jid, size: 160).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .center).padding(.bottom, 32)
                            VStack(alignment: .leading, spacing: 8) {
                                Text(familyName(member.jid)).font(.system(size: 24, weight: .semibold)).foregroundStyle(.white)
                                Text(member.status == "accepted" ? familyPresenceText(store.members.first(where: { $0.jid == member.jid }), available: store.signedIn && store.serviceReady) : "Family invitation")
                                    .font(.system(size: 12)).foregroundStyle(.white.opacity(0.8))
                            }.frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomLeading).padding(24)
                            Button { onBack() } label: {
                                Image(systemName: "arrow.left").font(.system(size: 20)).foregroundStyle(.white).frame(width: 44, height: 44)
                            }.accessibilityLabel("Back to conversation or family").frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading).padding(.top, 48).padding(.leading, 12)
                        }.frame(height: min(420, max(260, geometry.size.height * 0.52)))
                        VStack(alignment: .leading, spacing: 20) {
                            VStack(alignment: .leading, spacing: 6) {
                                Text("FAMILY ACCOUNT").font(.system(size: 10, weight: .medium)).tracking(1.5).foregroundStyle(colors.muted)
                                Text(member.jid).font(.system(size: 15)).foregroundStyle(colors.ink).textSelection(.enabled)
                            }
                            if member.status == "accepted" {
                                HStack {
                                    Text("Keep in touch").font(.system(size: 13)).foregroundStyle(colors.muted)
                                    Spacer()
                                    Button { onAction(.voice, member) } label: { Image(systemName: "phone").frame(width: 44, height: 44) }.accessibilityLabel("Voice call").disabled(!canCall)
                                    Button { onAction(.video, member) } label: { Image(systemName: "video").frame(width: 44, height: 44) }.accessibilityLabel("Video call").disabled(!canCall)
                                }.foregroundStyle(colors.accent)
                                Button { onAction(.message, member) } label: {
                                    Label("Message", systemImage: "bubble.left").font(.system(size: 15, weight: .medium))
                                        .frame(maxWidth: .infinity).padding(16).foregroundStyle(.white).background(colors.brand, in: Capsule())
                                }.buttonStyle(.plain)
                            } else {
                                Text(member.status == "incoming" ? "Accept this invitation to start calling and messaging." : "Your invitation is waiting for acceptance.")
                                    .font(.system(size: 14)).foregroundStyle(colors.muted)
                            }
                            if member.status == "incoming" { Button("Accept invitation") { onAction(.accept, member) }.buttonStyle(.borderedProminent).tint(colors.accent) }
                            Button { onAction(.remove, member) } label: {
                                Text(member.status == "accepted" ? "Remove from family" : member.status == "incoming" ? "Decline invitation" : "Cancel invitation")
                                    .font(.system(size: 13)).foregroundStyle(colors.muted).frame(maxWidth: .infinity)
                            }.padding(.vertical, 12)
                        }.padding(24).frame(maxWidth: 560)
                    }
                }.background(colors.panel).ignoresSafeArea(edges: .top)
                    .safeAreaInset(edge: .bottom, spacing: 0) {
                        FamilyFeatureBar(directory: true, unread: store.unreadCount,
                            contacts: { onAction(.contacts, member) },
                            chats: { onAction(.message, member) },
                            invite: { onAction(.invite, member) },
                            alerts: { onAction(.alerts, member) },
                            settings: { onAction(.settings, member) })
                    }
                }.onAppear { NativeAppearanceBridge.shared.update(owner: 7, lightIcons: true) }
            } else {
                VStack(spacing: 16) {
                    Text("This contact is no longer in your family.")
                    Button("Back", action: onBack)
                }.frame(maxWidth: .infinity, maxHeight: .infinity).background(colors.panel)
            }
        }.toolbar(.hidden, for: .navigationBar).toolbar(.hidden, for: .tabBar)
            .accessibilityIdentifier("family-contact-profile")
    }
}

private struct FamilyTopCorners: Shape {
    let radius: CGFloat
    var topRight: CGFloat? = nil
    func path(in rect: CGRect) -> Path {
        let left = min(radius, min(rect.width, rect.height) / 2)
        let right = min(topRight ?? radius, min(rect.width, rect.height) / 2)
        var p = Path()
        p.move(to: CGPoint(x: 0, y: rect.height)); p.addLine(to: CGPoint(x: 0, y: left))
        p.addQuadCurve(to: CGPoint(x: left, y: 0), control: .zero)
        p.addLine(to: CGPoint(x: rect.width - right, y: 0))
        p.addQuadCurve(to: CGPoint(x: rect.width, y: right), control: CGPoint(x: rect.width, y: 0))
        p.addLine(to: CGPoint(x: rect.width, y: rect.height)); p.closeSubpath(); return p
    }
}

private struct FamilyLandingIllustration: View {
    var body: some View {
        Image("FamilyLanding").resizable().scaledToFit()
            .accessibilityLabel("Three family homes sheltered by an arch and an olive branch")
    }
}


private func familyName(_ jid: String) -> String {
    let name = jid.components(separatedBy: "@")[0].replacingOccurrences(of: ".", with: " ")
        .replacingOccurrences(of: "_", with: " ").replacingOccurrences(of: "-", with: " ").capitalized
    return name.isEmpty ? "Family member" : name
}

private struct FamilyContactAvatar: View {
    let jid: String
    let size: CGFloat
    var ring = false
    var online = false
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject private var appearance = FamilyAppearance.shared
    private var colors: FamilyColors { appearance.palette(dark: colorScheme == .dark) }
    private var shade: (fill: Color, ink: Color) {
        [(colors.header, colors.onHeader), (colors.secondary, colors.onSecondary),
         (colors.tertiary, colors.onTertiary), (colors.field, colors.ink)][jid.utf8.reduce(0) { ($0 * 31 + Int($1)) % 4 }]
    }
    var body: some View {
        Text(familyName(jid).split(separator: " ").prefix(2).compactMap { $0.first }.map(String.init).joined())
            .font(.system(size: size * 0.30, weight: .medium)).foregroundStyle(shade.ink)
            .frame(width: ring ? size - 8 : size, height: ring ? size - 8 : size).background(shade.fill, in: Circle())
            .padding(ring ? 4 : 0).overlay(Circle().strokeBorder(ring ? colors.accent : .clear, lineWidth: 1.5))
            .accessibilityHidden(true)
            .overlay(alignment: .topTrailing) { if online { Circle().fill(colors.accent).frame(width: 9, height: 9).overlay(Circle().stroke(colors.panel, lineWidth: 2)) } }
    }
}

private struct FamilyCallAlertsSetup: View {
    let pairing: FamilyWebPairing
    @ObservedObject private var store = FamilyStore.shared
    @ObservedObject private var appearance = FamilyAppearance.shared
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.openURL) private var openURL
    @State private var copied = false
    private var colors: FamilyColors { appearance.palette(dark: colorScheme == .dark) }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                Image(systemName: "bell.badge").font(.system(size: 30)).foregroundStyle(colors.accent)
                Text("Temporary call alerts").font(.title2.weight(.semibold))
                Text("Get an alert when Deenly is closed. Tap the alert, then Open Deenly to answer before the call ends.")
                    .foregroundStyle(colors.muted)
                VStack(alignment: .leading, spacing: 12) {
                    Text("1. Copy your pairing code below.")
                    if ProcessInfo.processInfo.isiOSAppOnMac {
                        Text("2. Open setup in a browser that supports web notifications.")
                    } else {
                        Text("2. Open setup in Safari. Choose Share → Add to Home Screen, then open the new Call Alerts icon.")
                    }
                    Text("3. Paste the code in Call Alerts, tap Enable call alerts, and allow notifications.")
                }.font(.subheadline)
                if !ProcessInfo.processInfo.isiOSAppOnMac {
                    Text("Already installed? Copy the code, then open your Call Alerts Home Screen icon.")
                        .font(.footnote).foregroundStyle(colors.muted)
                }
                TimelineView(.periodic(from: .now, by: 1)) { context in
                    let expired = context.date >= pairing.expires
                    VStack(alignment: .leading, spacing: 12) {
                        Button(copied ? "Code copied" : "Copy pairing code") {
                            UIPasteboard.general.string = pairing.code; copied = true
                        }.buttonStyle(.borderedProminent).foregroundStyle(colors.onButton).disabled(expired)
                        Button("Open Call Alerts setup") {
                            UIPasteboard.general.string = pairing.code; copied = true
                            openURL(pairing.url)
                        }.buttonStyle(.bordered).disabled(expired)
                        Text(expired ? "This code expired. Get a new code below." : "This code expires at \(pairing.expires.formatted(date: .omitted, time: .shortened)).")
                            .font(.footnote).foregroundStyle(colors.muted)
                    }
                }
                Button("Get a new code") { copied = false; store.requestWebHelper() }
                if let message = store.message {
                    Text(message).font(.footnote).foregroundStyle(colors.error)
                }
                Text("Requires iOS 16.4+. Alerts stay enabled for 24 hours; pair again to renew. An alert opens Deenly—it does not answer automatically.")
                    .font(.footnote).foregroundStyle(colors.muted)
                Button("Done") { store.dismissWebHelper() }
            }.padding(28).frame(maxWidth: .infinity, alignment: .leading)
        }.background(colors.panel).foregroundStyle(colors.ink).tint(colors.accent)
            .presentationDetents([.large])
            .onChange(of: pairing.id) { _ in copied = false }
    }
}

struct FamilyCallPresentation: ViewModifier {
    var enabled = true
    @ObservedObject private var store = FamilyStore.shared
    @Environment(\.scenePhase) private var scenePhase
    @State private var minimizedID: String?

    func body(content: Content) -> some View {
        content.overlay(alignment: .top) {
            if enabled, let call = store.call, minimizedID == call.id {
                Button { minimizedID = nil } label: {
                    Label("Return to call · \(familyName(call.peer(store.me)))", systemImage: "phone.fill")
                        .lineLimit(1).foregroundStyle(.white).padding(.horizontal, 16).frame(minHeight: 46)
                        .background(Color(white: 0.10), in: Capsule())
                }.buttonStyle(.plain).padding(.horizontal).padding(.top, 6)
            }
        }
        .fullScreenCover(item: Binding(get: {
            enabled && store.call?.id != minimizedID ? store.call : nil
        }, set: { _ in })) { call in
            FamilyCallView(presentedCall: call) { minimizedID = call.id }.interactiveDismissDisabled()
        }
        .onChange(of: store.call?.id) { _ in minimizedID = nil }
        .onChange(of: scenePhase) { phase in
            if phase == .background { store.backgrounded() }
        }
    }
}

private struct FamilyCallView: View {
    let presentedCall: FamilyCallInfo
    let minimize: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Namespace private var identity
    @State private var appeared = false
    @State private var lastCall: FamilyCallInfo?
    @State private var videoPreviewPosition = CGPoint(x: 1, y: 0)
    @ObservedObject private var store = FamilyStore.shared
    @ObservedObject private var media = FamilyStore.shared.media
    @Environment(\.scenePhase) private var scenePhase

    private var callMotion: Animation? {
        reduceMotion ? nil : .timingCurve(0.4, 0, 0.2, 1, duration: 0.42)
    }
    private var controlMotion: Animation? { reduceMotion ? nil : .easeInOut(duration: 0.18) }
    private var revealed: Bool { appeared || reduceMotion }

    private let tray = Color(white: 0.10)
    private let button = Color(white: 0.15)
    private let secondary = Color(white: 0.87)
    private var call: FamilyCallInfo {
        if let current = store.call, current.id == presentedCall.id { return current }
        return lastCall ?? presentedCall
    }
    private var incoming: Bool { call.stage == "ringing" && call.callee == store.me }
    private var video: Bool { call.kind == "video" && !incoming }
    private var name: String { familyName(call.peer(store.me)) }

    var body: some View {
        GeometryReader { geometry in
            let size = geometry.size
            let wide = size.width > size.height && size.width >= 480
            let compact = size.height < 600
            VStack(spacing: 0) {
                header
                    .offset(y: revealed ? 0 : -12)
                    .opacity(revealed ? 1 : 0)
                if wide {
                    HStack(spacing: 12) {
                        stage(compact: compact)
                        dock(compact: true).frame(width: min(440, size.width * 0.42))
                    }.padding(12)
                } else {
                    stage(compact: compact).padding(.vertical, compact ? 4 : 10)
                    dock(compact: compact).frame(maxWidth: 460).padding(.horizontal, 15)
                }
            }.frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .animation(callMotion, value: appeared)
        .animation(callMotion, value: call.stage)
        .animation(controlMotion, value: store.mediaConnected)
        .background(Color(white: 0.055).ignoresSafeArea())
        .foregroundStyle(.white)
        .buttonStyle(.plain)
        .disabled(store.call?.id != presentedCall.id)
        .onChange(of: store.call?.version) { _ in
            if let current = store.call, current.id == presentedCall.id { lastCall = current }
        }
        .task(id: scenePhase) { if scenePhase == .active { await store.previewCamera() } }
        .onAppear {
            NativeAppearanceBridge.shared.setCallAppearance(lightIcons: true)
            appeared = true
        }
        .onDisappear {
            if store.call?.id == call.id && store.call?.stage == "ringing" { media.close() }
            NativeAppearanceBridge.shared.setCallAppearance(lightIcons: nil)
        }
    }

    private func initial(_ name: String, size: CGFloat) -> some View {
        Text(String(name.prefix(1)).uppercased()).font(.system(size: size * 0.52))
            .frame(width: size, height: size)
            .background(Color(red: 0.93, green: 0.44, blue: 0), in: Circle())
            .accessibilityHidden(true)
    }

    private func control(_ icon: String, _ title: String, fill: Color? = nil,
                         selected: Bool = false, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: 19, weight: .medium))
                .frame(width: 48, height: 48).background(fill ?? tray, in: Circle())
        }
        .animation(controlMotion, value: selected)
        .accessibilityLabel(Text(title))
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    private var header: some View {
        HStack(spacing: 8) {
            control("arrow.left", "Minimize call", action: minimize)
            if video {
                HStack(spacing: 8) {
                    initial(name, size: 30).matchedGeometryEffect(id: "caller", in: identity)
                    VStack(alignment: .leading, spacing: 1) {
                        Text(name).font(.system(size: 14))
                        callStatus.font(.system(size: 12)).foregroundStyle(secondary)
                    }.lineLimit(1)
                }.padding(.leading, 6).padding(.trailing, 12).frame(height: 44).background(button, in: Capsule())
            }
            Spacer(minLength: 0)
            if !incoming {
                control(store.speakerEnabled ? "speaker.wave.2.fill" : "phone.arrow.up.right",
                        "Speaker", selected: store.speakerEnabled) { store.speaker() }
                    .accessibilityValue(store.speakerEnabled ? "On" : "Off")
            }
        }.padding(.horizontal, 12)
    }

    private var callStatus: some View {
        TimelineView(.periodic(from: .now, by: 1)) { context in
            Text(status(incoming: incoming, stage: call.stage, now: context.date)).monospacedDigit()
        }
    }

    @ViewBuilder private func stage(compact: Bool) -> some View {
        if video {
            GeometryReader { geo in
                let size = geo.size
                let portrait = size.height > size.width && call.stage == "ringing"
                let width = portrait ? min(size.width * 0.76, max(210, size.height * 9 / 16)) : max(0, size.width - 20)
                let height = portrait ? min(size.height, width * 16 / 9) : size.height
                videoCard.frame(width: width, height: height)
                    .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .position(x: size.width / 2, y: size.height / 2)
            }
            .scaleEffect(revealed ? 1 : 0.93)
            .opacity(revealed ? 1 : 0)
            .transition(.opacity.combined(with: .scale(scale: 0.88)))
        } else {
            VStack(spacing: 6) {
                callStatus.font(.system(size: 14))
                Text(name).font(.system(size: compact ? 24 : 30)).lineLimit(2)
                    .minimumScaleFactor(0.75).multilineTextAlignment(.center)
                if !incoming { Text("Audio call").font(.system(size: 14)) }
                GeometryReader { geo in
                    let size = min(220, geo.size.width * 0.48, geo.size.height * 0.78)
                    initial(name, size: size)
                        .scaleEffect(revealed ? 1 : 0.55)
                        .matchedGeometryEffect(id: "caller", in: identity)
                        .position(x: geo.size.width / 2, y: geo.size.height / 2 - (geo.size.height - size) * 0.17)
                }
            }
            .padding(.horizontal, 10)
            .opacity(revealed ? 1 : 0)
            .transition(.opacity)
        }
    }

    @ViewBuilder private var localCamera: some View {
        if store.cameraEnabled, let track = media.localVideo {
            FamilyVideoRenderer(track: track, mirror: media.localPreviewMirrored, cornerRadius: 16, cropToFill: true)
        } else {
            Text(store.cameraEnabled ? "Starting your camera…" : "Your camera is off")
                .font(.system(size: 14)).multilineTextAlignment(.center)
                .padding(.bottom, call.stage == "ringing" ? 68 : 0)
        }
    }

    private var videoCard: some View {
        ZStack {
            Color(white: 0.13)
            if call.stage == "active" {
                if let track = media.remoteVideo {
                    FamilyVideoRenderer(track: track, mirror: false, cornerRadius: 16)
                } else {
                    Text("Waiting for video…").font(.system(size: 14)).padding(.bottom, 68)
                }
            }
            // Preserve the RTC renderer as the preview shrinks into its corner.
            FamilyDraggableVideoPreview(position: $videoPreviewPosition, expanded: call.stage == "ringing") {
                ZStack { Color(white: 0.13); localCamera }
            }
            .padding(call.stage == "ringing" ? 0 : 10)
            .padding(.bottom, call.stage == "ringing" ? 0 : 60)
        }
        .overlay(alignment: .bottom) {
            HStack(spacing: 4) {
                control("circle.dotted", store.faceBlurEnabled ? "Face blur on" : "Face blur off",
                        fill: store.faceBlurEnabled ? Color(red: 0.15, green: 0.28, blue: 0.22) : tray,
                        selected: store.faceBlurEnabled) { store.toggleFaceBlur() }
                    .accessibilityHint(store.faceBlurEnabled ? "Protects your preview and sent video" : "Your face is visible in sent video")
                Text(call.stage == "ringing" ? familyName(store.me) : name)
                    .font(.system(size: 16, weight: .medium)).lineLimit(1).frame(maxWidth: .infinity)
                control("arrow.triangle.2.circlepath.camera", "Flip") { store.switchCamera() }
                    .disabled(!store.cameraEnabled)
            }
            .padding(12)
            .background(LinearGradient(colors: [.clear, .black.opacity(0.6)], startPoint: .top, endPoint: .bottom))
        }
    }

    private func pill(_ icon: String, _ title: String, fill: Color, selected: Bool = false,
                      action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 5) {
                Image(systemName: icon).font(.system(size: 18))
                if incoming { Text(title).font(.system(size: 13)).lineLimit(1) }
            }
            .foregroundStyle(selected ? Color.black : Color.white)
            .frame(maxWidth: .infinity, minHeight: 48)
            .background(fill, in: Capsule())
        }
        .animation(controlMotion, value: selected)
        .accessibilityLabel(Text(title))
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    private func dock(compact: Bool) -> some View {
        VStack(spacing: 0) {
            Group {
                if let message = store.callMessage {
                    Text(message).foregroundStyle(Color(red: 1, green: 0.71, blue: 0.67))
                } else if store.muted {
                    Text("Your microphone is muted")
                } else if video && store.cameraEnabled && !store.faceBlurEnabled {
                    Text("Face blur off")
                } else if call.stage == "active" {
                    Text(FamilyConnectionRoute().label(route: store.connectionRoute))
                }
            }.foregroundStyle(secondary).font(.system(size: 13)).multilineTextAlignment(.center)
            if !store.me.isEmpty {
                HStack(spacing: 8) {
                    initial(familyName(store.me), size: 22)
                    Text(store.me.components(separatedBy: "/")[0]).font(.system(size: 14))
                        .foregroundStyle(secondary).lineLimit(1).truncationMode(.middle)
                }.padding(.top, compact ? 4 : 12).padding(.bottom, compact ? 10 : 34)
            }
            HStack(spacing: 8) {
                if incoming {
                    pill("phone.fill", "Accept", fill: Color(red: 0.09, green: 0.52, blue: 0.28)) { store.answer() }
                } else {
                    pill(video && store.cameraEnabled ? "video" : "video.slash.fill", "Camera",
                         fill: video ? (store.cameraEnabled ? button : secondary) : Color(red: 0.45, green: 0.35, blue: 0.34),
                         selected: video && !store.cameraEnabled) {
                        store.camera()
                        Task { await store.previewCamera() }
                    }.disabled(!video)
                    pill(store.muted ? "mic.slash.fill" : "mic", store.muted ? "Unmute" : "Mute",
                         fill: store.muted ? secondary : button, selected: store.muted) { store.mute() }
                }
                pill("phone.down.fill", incoming ? "Decline" : call.stage == "ringing" ? "Cancel" : "End call",
                     fill: Color(red: 0.85, green: 0.19, blue: 0.15)) { store.hangup() }
            }.padding(compact ? 8 : 14).background(tray, in: RoundedRectangle(cornerRadius: 24))
        }
        .scaleEffect(x: revealed ? 1 : 0.88, y: 1)
        .offset(y: revealed ? 0 : 32)
        .opacity(revealed ? 1 : 0)
        .animation(reduceMotion ? nil : .easeOut(duration: 0.31).delay(0.07), value: appeared)
        .animation(controlMotion, value: store.muted)
        .animation(controlMotion, value: store.faceBlurEnabled)
    }

    private func status(incoming: Bool, stage: String, now: Date) -> String {
        if incoming { return "Incoming \(call.kind) call" }
        if stage == "ringing" { return "Calling…" }
        if store.mediaConnected, let start = store.connectedAt {
            let seconds = max(0, Int(now.timeIntervalSince(start)))
            return String(format: "%02d:%02d", seconds / 60, seconds % 60)
        }
        return store.connectedAt == nil ? "Connecting…" : "Reconnecting…"
    }
}

/** A stable renderer moves within its safe video region, independently of the call controls. */
private struct FamilyDraggableVideoPreview<Content: View>: View {
    @Binding var position: CGPoint
    let expanded: Bool
    @GestureState private var translation: CGSize = .zero
    @ViewBuilder var content: () -> Content

    var body: some View {
        GeometryReader { geometry in
            let width = expanded ? geometry.size.width : min(104, geometry.size.width)
            let height = expanded ? geometry.size.height : min(148, geometry.size.height)
            let travelX = max(0, geometry.size.width - width)
            let travelY = max(0, geometry.size.height - height)
            let x = min(travelX, max(0, position.x * travelX + translation.width))
            let y = min(travelY, max(0, position.y * travelY + translation.height))
            content().frame(width: width, height: height)
                .clipShape(RoundedRectangle(cornerRadius: 16))
                .overlay(RoundedRectangle(cornerRadius: 16).stroke(.white.opacity(expanded ? 0 : 0.5), lineWidth: 1))
                .contentShape(Rectangle())
                .offset(x: x, y: y)
                .gesture(DragGesture(minimumDistance: 6)
                    .updating($translation) { value, current, _ in current = value.translation }
                    .onEnded { value in
                        if travelX > 0 {
                            let fraction = min(1, max(0, position.x + value.translation.width / travelX))
                            position.x = fraction < 0.5 ? 0 : 1
                        }
                        if travelY > 0 { position.y = min(1, max(0, position.y + value.translation.height / travelY)) }
                    })
                .allowsHitTesting(!expanded)
                .accessibilityHidden(expanded)
                .accessibilityLabel("Your video preview")
                .accessibilityHint("Drag to move your preview")
                .accessibilityAction(named: Text("Move preview left")) { position.x = 0 }
                .accessibilityAction(named: Text("Move preview right")) { position.x = 1 }
                .accessibilityAction(named: Text("Move preview up")) { position.y = max(0, position.y - 0.25) }
                .accessibilityAction(named: Text("Move preview down")) { position.y = min(1, position.y + 0.25) }
        }
    }
}

private struct FamilyVideoRenderer: UIViewRepresentable {
    let track: RTCVideoTrack?
    let mirror: Bool
    var cornerRadius: CGFloat = 0
    var cropToFill = false
    final class Coordinator { var track: RTCVideoTrack? }
    func makeCoordinator() -> Coordinator { Coordinator() }
    func makeUIView(context: Context) -> RTCMTLVideoView {
        let view = RTCMTLVideoView(frame: .zero)
        view.videoContentMode = cropToFill ? .scaleAspectFill : .scaleAspectFit
        view.clipsToBounds = true
        view.layer.cornerRadius = cornerRadius
        view.layer.cornerCurve = .continuous
        return view
    }
    func updateUIView(_ view: RTCMTLVideoView, context: Context) {
        view.videoContentMode = cropToFill ? .scaleAspectFill : .scaleAspectFit
        view.transform = mirror ? CGAffineTransform(scaleX: -1, y: 1) : .identity
        if context.coordinator.track !== track {
            context.coordinator.track?.remove(view)
            context.coordinator.track = track
            track?.add(view)
        }
    }
    static func dismantleUIView(_ view: RTCMTLVideoView, coordinator: Coordinator) {
        coordinator.track?.remove(view); coordinator.track = nil
    }
}

private struct FamilyMessageFrames: PreferenceKey {
    static var defaultValue: [String: CGRect] = [:]
    static func reduce(value: inout [String: CGRect], nextValue: () -> [String: CGRect]) {
        value.merge(nextValue(), uniquingKeysWith: { _, next in next })
    }
}

private struct FamilyChatView: View {
    let inline: Bool
    let obscured: Bool
    let onProfileAction: (FamilyProfileAction, FamilyMemberRow) -> Void
    @ObservedObject private var store = FamilyStore.shared
    @ObservedObject private var appearance = FamilyAppearance.shared
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Namespace private var profileMotion
    private var colors: FamilyColors { appearance.palette(dark: colorScheme == .dark) }
    @State private var details = false
    @State private var pendingProfileAction: (() -> Void)?
    @State private var visibleIDs: Set<String> = []
    @State private var isVisible = false
    private var peer: String { store.chatPeer ?? "" }
    var body: some View {
        VStack(spacing: 0) {
            if inline {
                HStack(spacing: 4) {
                    Button { store.closeChat() } label: {
                        Image(systemName: "chevron.backward").frame(width: 44, height: 44)
                    }.accessibilityLabel("Back to chats")
                    Button { details = true } label: { chatTitle }
                        .accessibilityLabel("Contact details for \(familyName(peer))")
                    Spacer(minLength: 0)
                    callActions
                }.padding(.horizontal, 8).padding(.vertical, 8)
                Divider()
            }
            ScrollViewReader { proxy in
                GeometryReader { viewport in
                ScrollView {
                    LazyVStack(spacing: 4) {
                        if store.chatLoading { ProgressView().padding(12) }
                        else if store.nextBefore > 0 { Button("Earlier messages") { store.loadMessages(older: true) }.font(.footnote) }
                        else if store.messages.isEmpty { Text("Say salaam to \(familyName(peer))").font(.footnote).foregroundStyle(colors.muted).padding(24) }
                        let messages = store.messages
                        ForEach(Array(messages.enumerated()), id: \.element.id) { index, message in
                            messageRow(message, previous: index == 0 ? nil : messages[index - 1]).id(message.id)
                                .background(GeometryReader { geometry in
                                    Color.clear.preference(key: FamilyMessageFrames.self,
                                        value: [message.id: geometry.frame(in: .named("familyChatViewport"))])
                                })
                        }
                    }.padding(18)
                }.background(colors.panel)
                    .coordinateSpace(name: "familyChatViewport")
                    .onPreferenceChange(FamilyMessageFrames.self) { frames in
                        let policy = FamilyMessageReceiptPolicy()
                        let next: Set<String> = Set(frames.compactMap { id, rect in
                            policy.visible(top: Float(rect.minY), height: Float(rect.height),
                                viewportStart: 0, viewportEnd: Float(viewport.size.height)) ? id : nil
                        })
                        if next != visibleIDs { visibleIDs = next; readVisible() }
                    }
                    .onChange(of: store.messages.last?.id) { id in
                        if let id { withAnimation { proxy.scrollTo(id, anchor: .bottom) } }
                        readVisible()
                    }
                }
            }
            if let error = store.chatError {
                HStack {
                    Text(error).font(.system(size: 12)).foregroundStyle(colors.error)
                    Spacer()
                    Button("Refresh") { store.loadMessages() }.font(.footnote)
                }.padding(.horizontal, 18).padding(.vertical, 8).background(colors.panel)
            }
            HStack(alignment: .bottom, spacing: 10) {
                Menu {
                    Button("Voice call") { store.startCall(peer, video: false) }.disabled(!store.serviceReady || store.call != nil)
                    Button("Video call") { store.startCall(peer, video: true) }.disabled(!store.serviceReady || store.call != nil)
                    Button("Contact details") { details = true }
                } label: {
                    Image(systemName: "plus").font(.system(size: 16, weight: .medium)).foregroundStyle(colors.onTertiary)
                        .frame(width: 28, height: 28).background(colors.tertiary, in: Circle()).frame(width: 36, height: 40)
                }.accessibilityLabel("Conversation actions")
                TextField("Message", text: $store.chatDraft, axis: .vertical).lineLimit(1...5)
                    .font(.system(size: 15)).padding(14).background(colors.field, in: RoundedRectangle(cornerRadius: 24))
                Button { store.sendMessage() } label: {
                    Group {
                        if store.chatSending { ProgressView().tint(colors.onButton) }
                        else { Image(systemName: "paperplane").font(.system(size: 21, weight: .medium)) }
                    }.foregroundStyle(colors.accent).frame(width: 44, height: 48)
                }.disabled(!store.connected || store.chatSending || store.chatDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    .accessibilityLabel("Send message")
            }.padding(16).background(colors.panel)
        }
        .frame(maxWidth: .infinity)
        .background(colors.panel.ignoresSafeArea())
        .navigationTitle("").navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(colors.panel, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .toolbar(inline ? .hidden : .visible, for: .navigationBar)
        .toolbar {
            if !inline {
                ToolbarItem(placement: .principal) { chatTitle }
                ToolbarItemGroup(placement: .navigationBarTrailing) {
                    callActions
                    Button { details = true } label: { Image(systemName: "info.circle") }.accessibilityLabel("Contact details")
                }
            }
        }.tint(colors.accent)
        .navigationDestination(isPresented: $details) {
            FamilyContactProfileView(jid: peer, onBack: { details = false }) { action, member in
                pendingProfileAction = { onProfileAction(action, member) }
                details = false
            }
            .navigationMorph(from: peer, in: profileMotion, reduceMotion: reduceMotion)
            .onDisappear {
                let action = pendingProfileAction
                pendingProfileAction = nil
                action?()
            }
        }
        .onAppear {
            isVisible = true
            readVisible()
            NativeAppearanceBridge.shared.update(owner: 7, lightIcons: colorScheme == .dark)
        }
        .onDisappear { isVisible = false }
        .onChange(of: obscured) { _ in readVisible() }
        .onChange(of: colorScheme) { _ in NativeAppearanceBridge.shared.update(owner: 7, lightIcons: colorScheme == .dark) }
        .onChange(of: scenePhase) { _ in readVisible() }
        .onChange(of: store.call?.id) { _ in readVisible() }
        .onChange(of: details) { _ in readVisible() }
        .onChange(of: store.connected) { _ in readVisible() }
    }

    private var chatTitle: some View {
        HStack(spacing: 8) {
            FamilyContactAvatar(jid: peer, size: 28)
                .navigationMorphSource(peer, in: profileMotion, reduceMotion: reduceMotion)
            VStack(alignment: .leading, spacing: 2) {
                Text(familyName(peer)).font(.system(size: 15, weight: .semibold)).foregroundStyle(colors.ink).lineLimit(1)
                Text(familyPresenceText(store.members.first(where: { $0.jid == peer }), available: store.serviceReady))
                    .font(.system(size: 10)).foregroundStyle(colors.muted)
            }
        }
    }

    @ViewBuilder private var callActions: some View {
        Button { store.startCall(peer, video: false) } label: {
            Image(systemName: "phone").frame(minWidth: inline ? 44 : nil, minHeight: inline ? 44 : nil)
        }.accessibilityLabel("Voice call").disabled(!store.serviceReady || store.call != nil)
        Button { store.startCall(peer, video: true) } label: {
            Image(systemName: "video").frame(minWidth: inline ? 44 : nil, minHeight: inline ? 44 : nil)
        }.accessibilityLabel("Video call").disabled(!store.serviceReady || store.call != nil)
    }

    private func readVisible() {
        guard isVisible, !obscured, scenePhase == .active, store.call == nil, !details else { return }
        store.markChatRead(ids: visibleIDs)
    }
    private func messageRow(_ message: FamilyChatMessage, previous: FamilyChatMessage?) -> some View {
        let date = Date(timeIntervalSince1970: Double(message.createdAt) / 1000)
        let newDay = previous == nil || !Calendar.current.isDate(date, inSameDayAs: Date(timeIntervalSince1970: Double(previous!.createdAt) / 1000))
        let newGroup = newDay || previous?.call != nil || message.call != nil || previous?.from != message.from || message.createdAt - (previous?.createdAt ?? 0) > 300000
        let mine = message.from == store.me
        return VStack(spacing: 4) {
            if newDay {
                Text(Calendar.current.isDateInToday(date) ? "Today" : Calendar.current.isDateInYesterday(date) ? "Yesterday" : date.formatted(date: .abbreviated, time: .omitted))
                    .font(.system(size: 10)).foregroundStyle(colors.muted).padding(.vertical, 20)
            }
            if let call = message.call {
                callHistoryRow(message, call: call, date: date)
            } else {
            HStack(alignment: .bottom, spacing: 7) {
                if mine { Spacer(minLength: 48) }
                else if newGroup { FamilyContactAvatar(jid: peer, size: 26).padding(.bottom, 14) }
                else { Color.clear.frame(width: 26, height: 1) }
                VStack(alignment: mine ? .trailing : .leading, spacing: 4) {
                    Text(message.text).font(.system(size: 14)).textSelection(.enabled).lineSpacing(3)
                        .padding(.horizontal, 13).padding(.vertical, 10)
                        .foregroundStyle(mine ? colors.onButton : colors.onSecondary)
                        .background(mine ? colors.accent : colors.secondary, in: RoundedRectangle(cornerRadius: 18))
                    HStack(spacing: 4) {
                        Text(date, style: .time).font(.system(size: 9)).foregroundStyle(colors.muted)
                        if mine {
                            HStack(spacing: -4) {
                                Image(systemName: "checkmark")
                                if message.deliveredAt > 0 || message.seenAt > 0 { Image(systemName: "checkmark") }
                            }.font(.system(size: 10, weight: .semibold))
                                .foregroundStyle(message.seenAt > 0 ? colors.accent : colors.muted)
                                .accessibilityElement(children: .ignore)
                                .accessibilityLabel(FamilyMessageReceiptPolicy().label(deliveredAt: message.deliveredAt, seenAt: message.seenAt))
                        }
                    }.padding(.horizontal, 4)
                }.frame(maxWidth: inline ? 460 : 260, alignment: mine ? .trailing : .leading)
                if !mine { Spacer(minLength: 48) }
            }.padding(.top, newGroup && !newDay ? 12 : 0)
            }
        }.frame(maxWidth: .infinity)
    }
    private func callHistoryRow(_ message: FamilyChatMessage, call: FamilyChatCall, date: Date) -> some View {
        let policy = FamilyCallHistoryPolicy()
        let outgoing = message.from == store.me
        let missed = policy.missed(outcome: call.outcome, outgoing: outgoing)
        return HStack(spacing: 12) {
            Image(systemName: call.kind == "video" ? "video" : "phone")
                .foregroundStyle(missed ? colors.error : colors.accent)
                .frame(width: 44, height: 44).background(colors.header, in: Circle())
            VStack(alignment: .leading, spacing: 4) {
                Text(policy.title(kind: call.kind)).font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(missed ? colors.error : colors.ink)
                Text("\(policy.direction(outgoing: outgoing)) · \(policy.status(outcome: call.outcome, outgoing: outgoing))")
                    .font(.system(size: 12)).foregroundStyle(colors.muted)
                HStack(spacing: 4) {
                    Text(date, style: .time)
                    if let seconds = call.durationSeconds { Text("· \(policy.duration(seconds: seconds))") }
                }.font(.system(size: 11)).foregroundStyle(colors.muted)
            }
            Spacer(minLength: 0)
        }.padding(16).frame(maxWidth: 320, alignment: .leading)
            .background(colors.field, in: RoundedRectangle(cornerRadius: 16))
            .frame(maxWidth: .infinity).padding(.vertical, 10).accessibilityElement(children: .combine)
    }
}

enum FamilyArtworkIcon: String {
    case chats = "FamilyChats"
    case contacts = "FamilyContacts"
    case notifications = "FamilyNotifications"
    case settings = "FamilySettings"

    var glyph: some View {
        Image(rawValue)
            .renderingMode(.template)
            .resizable()
            .interpolation(.high)
            .scaledToFit()
    }

    @MainActor
    static let contactsTabImage: Image = {
        guard let source = UIImage(named: FamilyArtworkIcon.contacts.rawValue) else {
            return Image(systemName: "person.2")
        }
        let size = CGSize(width: 22, height: 22)
        let image = UIGraphicsImageRenderer(size: size).image { context in
            context.cgContext.interpolationQuality = .high
            source.draw(in: CGRect(origin: .zero, size: size))
        }
        return Image(uiImage: image.withRenderingMode(.alwaysTemplate))
    }()
}

private struct FamilyFeatureBar: View {
    let directory: Bool
    let unread: Int
    let contacts: () -> Void
    let chats: () -> Void
    let invite: () -> Void
    let alerts: () -> Void
    let settings: () -> Void
    var highlightInvite = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Namespace private var selection
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject private var appearance = FamilyAppearance.shared
    private var colors: FamilyColors { appearance.palette(dark: colorScheme == .dark) }
    var body: some View {
        ZStack(alignment: .top) {
            HStack(spacing: 0) {
                barButton(.contacts, title: "Family contacts", active: directory, action: contacts)
                Spacer(minLength: 0)
                barButton(.chats, title: "Family chats", active: !directory, action: chats)
                Spacer().frame(width: 80)
                barButton(.notifications, title: "Family notifications", active: false, badgeCount: unread, action: alerts)
                    .accessibilityValue(unread > 0 ? "\(unread) unread notifications" : "No unread notifications")
                Spacer(minLength: 0)
                barButton(.settings, title: "Family settings", active: false, action: settings)
            }
            .padding(.horizontal, 24)
            .padding(.top, 24)
            .frame(maxWidth: 480).frame(height: 92)
            .animation(reduceMotion ? nil : .spring(response: 0.32, dampingFraction: 0.86), value: directory)
            Button(action: invite) {
                Image(systemName: "person.badge.plus")
                    .font(.system(size: 25, weight: .semibold))
                    .foregroundStyle(colors.onTertiary)
                    .frame(width: 64, height: 64).background(colors.tertiary, in: Circle())
            }
            .accessibilityLabel("Invite a member")
            .background(GeometryReader { proxy in
                Color.clear.preference(key: FamilyGuideAnchorKey.self, value: proxy.frame(in: .named("familyGuide")))
            })
            .overlay {
                if highlightInvite {
                    ZStack {
                        Circle().strokeBorder(colors.accent.opacity(0.84), lineWidth: 1.5)
                            .padding(-3)
                        if !reduceMotion {
                            FamilyInviteRipple(color: colors.accent)
                        }
                    }
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
                }
            }
        }.frame(maxWidth: .infinity).background(colors.panel.ignoresSafeArea(edges: .bottom))
    }
    private func barButton(_ icon: FamilyArtworkIcon, title: String, active: Bool, badgeCount: Int = 0, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            icon.glyph
                .frame(width: 22, height: 22)
                .foregroundStyle(active || badgeCount > 0 ? colors.accent : colors.muted)
                .frame(width: 24, height: 24)
                .overlay(alignment: .topTrailing) {
                    if badgeCount > 0 {
                        Text("\(min(badgeCount, 99))")
                            .font(.system(size: 11, weight: .medium))
                            .foregroundStyle(colors.onError)
                            .lineLimit(1)
                            .fixedSize()
                            .padding(.horizontal, 4)
                            .frame(minWidth: 16, minHeight: 16)
                            .background(colors.error, in: Capsule())
                            .offset(x: 6, y: -5)
                            .allowsHitTesting(false)
                            .accessibilityHidden(true)
                    }
                }
                .frame(width: 44, height: 44)
                .background {
                    if active {
                        if reduceMotion {
                            Circle().fill(colors.accent.opacity(0.14)).frame(width: 36, height: 36)
                        } else {
                            Circle().fill(colors.accent.opacity(0.14)).frame(width: 36, height: 36)
                                .matchedGeometryEffect(id: "selection", in: selection)
                                .transition(.identity)
                        }
                    }
                }
                .contentShape(Rectangle())
        }
        .accessibilityLabel(title)
        .accessibilityAddTraits(active ? .isSelected : [])
    }
}


private struct FamilyInviteRipple: View {
    let color: Color
    @State private var expanded = false

    var body: some View {
        Circle().strokeBorder(color, lineWidth: 1.5)
            .padding(-3)
            .scaleEffect(expanded ? 1.28 : 1)
            .opacity(expanded ? 0 : 0.36)
            .task {
                withAnimation(.easeOut(duration: 0.95)) { expanded = true }
            }
    }
}


private struct FamilyGuideAnchorKey: PreferenceKey {
    static let defaultValue: CGRect = .zero
    static func reduce(value: inout CGRect, nextValue: () -> CGRect) {
        let next = nextValue()
        if !next.isEmpty { value = next }
    }
}

private struct FamilyGuideOverlay: View {
    let target: CGRect
    let colors: FamilyColors
    let onDismiss: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var appeared = false

    var body: some View {
        GeometryReader { geometry in
            let bounds = CGRect(origin: .zero, size: geometry.size)
            let hole = target.insetBy(dx: -6, dy: -6).intersection(bounds)
            let edge: CGFloat = 16
            let top = geometry.safeAreaInsets.top + edge
            let bottom = bounds.height - geometry.safeAreaInsets.bottom - edge
            let above = max(0, hole.minY - top - edge)
            let below = max(0, bottom - hole.maxY - edge)
            let left = max(0, hole.minX - edge * 2)
            let right = max(0, bounds.width - hole.maxX - edge * 2)
            let beside = max(above, below) < 240 && max(left, right) >= 280
            let cardWidth = min(360, beside ? max(left, right) : max(0, bounds.width - edge * 2))
            let cardHeight = min(360, beside ? max(0, bottom - top) : max(above, below))
            let cardX = beside ? (right >= left ? hole.maxX + edge : hole.minX - edge - cardWidth) : (bounds.width - cardWidth) / 2
            let preferredY = beside ? hole.midY - cardHeight / 2 : (above >= below ? hole.minY - edge - cardHeight : hole.maxY + edge)
            let cardY = max(top, min(max(top, bottom - cardHeight), preferredY))
            let barriers = [
                CGRect(x: 0, y: 0, width: bounds.width, height: max(0, hole.minY)),
                CGRect(x: 0, y: hole.maxY, width: bounds.width, height: max(0, bounds.height - hole.maxY)),
                CGRect(x: 0, y: hole.minY, width: max(0, hole.minX), height: hole.height),
                CGRect(x: hole.maxX, y: hole.minY, width: max(0, bounds.width - hole.maxX), height: hole.height),
            ]
            ZStack(alignment: .topLeading) {
                Path { path in
                    path.addRect(bounds)
                    path.addRoundedRect(in: hole, cornerSize: CGSize(width: 24, height: 24))
                }.fill(.black.opacity(0.64), style: FillStyle(eoFill: true))
                    .allowsHitTesting(false).accessibilityHidden(true)
                RoundedRectangle(cornerRadius: 24).strokeBorder(colors.accent.opacity(0.9), lineWidth: 2)
                    .frame(width: hole.width, height: hole.height)
                    .position(x: hole.midX, y: hole.midY).allowsHitTesting(false).accessibilityHidden(true)
                ForEach(0..<barriers.count, id: \.self) { index in
                    let rect = barriers[index]
                    Color.clear.frame(width: rect.width, height: rect.height).contentShape(Rectangle())
                        .onTapGesture { }.position(x: rect.midX, y: rect.midY).accessibilityHidden(true)
                }
                VStack(alignment: .leading, spacing: 14) {
                    HStack {
                        Label("1 of 1", systemImage: "heart").font(.subheadline.weight(.medium))
                            .padding(.horizontal, 10).padding(.vertical, 7)
                            .background(colors.field, in: Capsule())
                        Spacer()
                        Button("Skip", action: onDismiss).accessibilityIdentifier("appGuideTipDismiss")
                    }
                    Capsule().fill(colors.accent).frame(height: 3)
                    ScrollView {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Connect with family").font(.title2.weight(.semibold)).accessibilityAddTraits(.isHeader)
                            Text("Tap + to invite a family member. You can chat or call after they accept.")
                                .font(.body).foregroundStyle(colors.muted).fixedSize(horizontal: false, vertical: true)
                        }.frame(maxWidth: .infinity, alignment: .leading)
                    }
                    HStack {
                        Spacer()
                        Button("Done", action: onDismiss).buttonStyle(.borderedProminent)
                            .frame(minHeight: 48).accessibilityIdentifier("appGuideNext")
                    }
                }
                .padding(20).foregroundStyle(colors.ink).tint(colors.accent)
                .frame(width: cardWidth, height: cardHeight)
                .background(colors.panel, in: RoundedRectangle(cornerRadius: 24))
                .shadow(color: .black.opacity(0.2), radius: 16, y: 8)
                .offset(x: cardX, y: cardY)
                .accessibilityElement(children: .contain).accessibilityAddTraits(.isModal)
                .accessibilityIdentifier("appGuideTip")
            }.opacity(appeared ? 1 : 0)
                .onAppear { withAnimation(reduceMotion ? nil : .easeInOut(duration: 0.4)) { appeared = true } }
        }
    }
}

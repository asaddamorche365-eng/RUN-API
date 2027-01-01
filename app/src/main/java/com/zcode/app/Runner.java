package com.zcode.app;

import android.content.*;
import android.net.Uri;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

// Runs the redesign steps one by one. Static, so it keeps going if the screen is recreated.
final class Runner {
    private static String REPO = "/repos/asaddamorche365-eng/x-reply-apk";
    private static String UI = "app/src/main/java/com/memoo/app/ui/";
    private static String BRANCH = "zcode-changes";
    private static final String PROMPT = "You are redesigning the UI of the Android app MEMOO (Kotlin, Jetpack Compose). It does AI X (Twitter) replies, collects X links from Telegram and has chat.\n"
            + "Design: dark, near-monochrome halftone / dot-matrix look with one accent colour, an 'agent automation at work' feel (flowing connections, pulses), consistent shapes and icons, smooth animations (screen enter, press scale, list items, typing, loading). Animate transform and alpha where possible.\n"
            + "Rules: change only the UI. Keep every feature, button, public function signature, state and data call working. No new libraries. Keep the name MEMOO. "
            + "Change only the attached files and create no new files. Return each changed file COMPLETE, never shortened, in a code block whose first line is ```kotlin followed by the exact full path. "
            + "Screenshots, if attached, show the current screens.\n\nThis step: ";
    // For steps on very large files: small edits instead of whole files
    private static final String EDIT_PROMPT = "You are improving the Android app MEMOO (Kotlin, Jetpack Compose). The files are large, so do NOT return whole existing files. "
            + "A NEW file is returned complete in a block starting with ```kotlin followed by its exact full path. "
            + "A change to an existing file is returned in a block starting with ```edit followed by the exact full path, holding one or more parts written exactly as:\n"
            + "<<<<<<< OLD\nlines copied exactly from the file, enough to occur only once\n=======\nreplacement lines\n>>>>>>> NEW\n"
            + "Keep every feature working and add no libraries.\n\nThis step: ";
    private static final String BIRD = "Three changes.\n"
            + "1) Home header bird: make it far more detailed and move like a real bird. Keep the ASCII-glyph art look and the public signatures of MemooLogo. "
            + "Build it from separate articulated parts: head with eye and beak, body, tail fan, and two wings (near and far) with shoulder, elbow and wrist joints and separate flight feathers. "
            + "Real flap cycle: strong downstroke with the wing fully spread, upstroke with the wing folded at the wrist and feather tips trailing behind, body bobbing against the wings, "
            + "head kept steady, tail adjusting, a short glide now and then, banking while it flies across in the intro. Precompute what you can and keep drawing cheap; respect reduced motion. "
            + "BirdArt and BirdFlight may be rewritten completely.\n"
            + "2) Floating bubble (BubbleService): no animated icon. Show only a still picture, R.drawable.ic_launcher_foreground, centre-cropped into the circle (scale it about 1.45x to hide its empty margin), "
            + "in the bubble and anywhere else the service draws the ASCII bird. Delete BirdBubbleView flapping, BubbleArt and every use of BirdArt and BirdFlight in that file. "
            + "Keep drag, drag-to-close, edge settle and tap to open.\n"
            + "3) Redesign the floating panel inside the Telegram Web screen (assets/tg_panel.js): a new, clean, compact look matching the app theme (collapsed pill and expanded card, clear count and progress, large touch targets). "
            + "Change only CSS and markup building; the link collecting, sweeping, saving and the window.MemooTg calls must work exactly as before.";
    private static final String CHAT = "A bigger step: split Home and Chat.\n"
            + "1) New screens/DashboardScreen.kt and make it the Home tab: information only, no chat input. Keep the MemooLogo header and show everything at a glance: "
            + "today's replies against the daily goal, pending links and folders, each AI account with its status and what is running now, recent activity, and shortcuts to Links, Agent, History and Telegram. "
            + "Use the same data calls as HomeScreen.kt (read only; leave it in place).\n"
            + "2) New screens/ChatTabScreen.kt and add a 'Chat' tab to the bottom bar right beside Agent, with its own icon; make the bar fit six tabs on a narrow phone. "
            + "The image 'chatref' is the layout reference: calm dark page, small round buttons at the top, a centred mark with a greeting by time of day, and a large rounded input pill at the bottom. "
            + "Use the MEMOO bird or wordmark as the mark and MEMOO colours; do not copy the other app's logo or name. Show only buttons that really work (account picker, chat list, new chat, send). "
            + "The chat list shows all saved chats of every account; opening one selects that account and chat the same way DirectChatScreen does, then navigates to 'chat'. "
            + "Sending sets ChatDraft.pending and navigates to 'chat'.\n"
            + "3) Restyle DirectChatScreen.kt with the same separate chat design (header, background, bubbles, input pill), so every chat looks like one family, different from the rest of the app.";
    private static final String LOGO = "1) Fix the build error `LinksScreen.kt:34 Unresolved reference 'matchParentSize'` (it is a BoxScope member, so it cannot be imported).\n"
            + "2) Redesign the MEMOO header logo on the home screen. In the screenshot 'header' the current dot-matrix board (circled in red) does not fit the screen well. "
            + "Create components/MemooLogo.kt: an animated bird logo made of ASCII characters in the spirit of the image 'bird' (draw your own bird; wings flap and characters shimmer), "
            + "with the MEMOO wordmark beside it, sized from the available width so it never clips, next to the existing mute button.\n"
            + "3) Offer two wordmark fonts: 'Dot' (the current dot-matrix look) and 'Toon' (chunky irregular hand-cut letters like the red 'Aa' in image 'font'). "
            + "Draw the M, E and O of the Toon style yourself with Canvas paths; use no font file. "
            + "Add a choice between Dot and Toon in the Look card of Settings, stored in SharedPreferences, applied immediately.";
    private static final String PERCH = "Animate the MEMOO header logo as one scene with the bird.\n1) The MEMOO wordmark must be drawn in the same ASCII-glyph art style as the bird, and be alive: glyphs shimmer and the letters move gently. Keep it clearly readable.\n2) The bird stays at one spot instead of crossing the screen: it flies around in small loops and turns above the wordmark, then lands and sits on top of the letters. While sitting it looks around, turns to face the other way, ruffles its feathers, and after a while takes off, circles and lands again. Flap, landing and take-off must look like a real bird.\n3) The wordmark reacts to the bird: the letter it lands on dips and springs back with a small ripple through the other letters, and glyphs near the wings stir while it flies.\nKeep the public signatures of MemooLogo and MemooIntro, both wordmark choices in Settings working, reduced motion (a still bird sitting on the word) and cheap drawing. \nIn HomeScreen.kt change only the header height if the bird needs room, so nothing is clipped and the mute button stays.";
    // Title, task, screenshots, files under ui/ (+ marks a new file)
    private static final String FOLDER = "Redesign the folder card and everything inside a folder, matching the app's current dark, mint-accent, dot-matrix theme "
            + "(these still use the old purple style, see images 'folders' and 'folderitem').\\n"
            + "1) Folder card in the Links list: new layout with icon, name, time, status chip, an animated progress bar, pending/done/total counts, Continue, download and delete.\\n"
            + "2) Inside a folder: header, Pending/Done/All tabs with a sliding indicator, and each link card (number, author, post text, link, reply box, Open, Copy, Done).\\n"
            + "Use Theme colours only, add press and list-enter animations, keep every action and function signature, and keep content clear of the bottom nav bar.";
    private static final String ICONS = "Two things, in the current dark, mint-accent, dot-matrix theme.\\n"
            + "1) Animated icons: create components/AnimatedIcons.kt with icons drawn on Canvas, each with its own meaningful motion "
            + "(home, agent robot blinking, chat dots typing, link chaining, history hand turning, settings sliders moving, and the Settings row icons). "
            + "Use them in the bottom nav bar and in Settings. The selected icon animates continuously; others animate once when tapped or shown.\\n"
            + "2) Redesign the Workflow screen: a clear node-and-connector flow with pulses travelling between steps, animated step entry and a clear active state. "
            + "Keep every action and function signature and keep content clear of the bottom nav bar.\nReturn WorkflowScreen.kt as a complete ```kotlin file, never as edit blocks.";
    private static final String DECOR = "The app uses far too many thin dotted lines, dashed tracks and connector dots as decoration (circled in red in image 'lines'). "
            + "Remove them and replace them with something genuinely creative and aesthetic. You choose the idea: for example soft aurora light, layered frosted glass, "
            + "a slowly morphing liquid shape behind a focal icon, drifting particles with depth, gentle light sweeps across a surface. "
            + "It must feel calm, premium and intentional, never flashy, cheap or gaudy: one focal effect per screen, the existing mint and dark palette, lots of breathing room.\\n"
            + "Put the reusable pieces in a new file components/Decor.kt and use them in the bottom nav bar, Home, History and Agent screens, including empty states. "
            + "Change only decoration; keep every feature. Keep animations cheap (Canvas, few infinite transitions).";
    private static final String PAGES = "Give these newer screens a proper, creative and aesthetic new design in the current dark, mint-accent theme. Calm and premium, not flashy; "
            + "no dotted connector lines. Reuse components/Decor.kt where it fits.\\n"
            + "1) LoginScreen.kt, the 'Continue with Google' page: a memorable hero with the MEMOO identity, a clear Google button, the second account button, loading and error states.\\n"
            + "2) AccountLoginScreen.kt, the account create/login page: a clean header with provider and connection status around the web page, clear 'Pin this chat' and 'I'm logged in' actions.\\n"
            + "3) The profile section (ProfilePanel in SettingsScreen.kt): a real profile card with avatar, email, version and account actions.\\n"
            + "4) TgAutoScreen.kt, the Telegram tab: header, Telegram login card, session cards, time and timezone pickers, group picker dialog and last runs.\\n"
            + "Change only the UI. Keep all sign-in, session detection, scheduling and sending logic and all function signatures exactly as they are.";
    private static final String SIGNIN = "Redesign the first page of the signup flow (image 'create' shows it now: it looks plain and empty) and add a login page; today there is only 'create account'.\\n"
            + "1) Make a new, creative but calm design for OnboardingScreen in the current dark, mint-accent theme, with a real hero, good use of the whole height and smooth step transitions.\\n"
            + "2) Add a clear switch between 'Create account' and 'Log in'. Create keeps the present flow: Gmail, code, X and Telegram username. "
            + "Log in is Gmail then code, using the same AccountApi.sendCode and verify. The server now keeps accounts: AccountApi.verify restores a saved one by itself and the signup screen closes on its own. If there is no saved account, continue with the X and Telegram step. Do not change Account.kt or add local copies.\\n"
            + "Keep the server calls and the rest of the app working. The Google page comes after this flow and stays as it is.";
    private static final String PROFILE = "Give the Profile tab (image 'profile') and the Random Activity tab (image 'random') a completely new, creative, calm design in the dark mint theme. "
            + "Profile: a rich identity card, stats that count up, access date and credit as a clear plan panel, plan packages as proper cards with one highlighted. "
            + "Random: a better website input and site tiles with life and depth. No dotted line decoration. Change only the UI and keep every action.";
    private static final String ORB = "In image 'orb' the circled element (a soft morphing blob with a sparkle icon in the Agent header) is liked, but it should feel alive. "
            + "Make it properly animated (slow morph, gentle glow, sparkles that twinkle) and create matching animated header elements for the History screen and other empty states, "
            + "each with its own icon and motion. Reuse components/Decor.kt. Keep animations cheap and change only decoration.";
    private static final String TGTIME = "Redesign the Telegram Sessions section (image 'sessions') and add these, keeping all other logic:\\n"
            + "1) Time: a 12h / 24h switch (remembered in SharedPreferences) and AM / PM when 12h is chosen, next to the BD / UTC choice. Stored item time stays 24h \"HH:mm\".\\n"
            + "2) After a message is sent, only the 'Message or link' field becomes empty; group, time, name and schedule switch stay. "
            + "Clear it after a successful manual Send. For scheduled sends the server now does this: add \"clearSent\": true to the body of the schedule sync request, "
            + "and for every item in the response with \"sent\": true set that local item's text to empty and save, before anything is sent to the server again. "
            + "Do not clear text the user typed after that sync request left. Show a short 'Sent, add the next link' hint on an empty enabled session.\\n"
            + "3) New, clean design of the session card and time picker with smooth animation.\\n"
            + "4) One card per group, following the hand drawing 'groupsketch'. Today every session is its own card, which is cluttered. Group sessions that have the same chat and topicId: "
            + "the group name (and topic) once at the top, then each session as a compact block inside the same card (session name and switch, then the message/link field with the time beside it, "
            + "Send and Delete), and one '+ Add more session for this group' at the bottom that appends Session 2, 3 and so on to that card. "
            + "This is only how they are shown: keep the stored item list, ids and sync format as they are. Adding another group still makes a new card.";
    private static final String HISTORY = "Redesign the History tab (image 'history2' shows it now) in the dark mint theme, calm and clean, no dotted line decoration. Keep every action and filter.\\n"
            + "1) Today replies and Total replies take too much room: show both side by side inside one small, thin, flat box.\\n"
            + "2) Under it, one row: the signed-in user's X avatar and name (AccountStore.account x) on the left and the Connections button on the right.\\n"
            + "3) Each history item looks like a reply thread on X: the original post first (author avatar letter, @author, post text cut to 2 lines, never the full post), "
            + "a thin thread connector down to the user's reply with their own avatar, name, handle and time. Keep open / copy / delete actions as small icons.\\n"
            + "4) Show a small 'project' chip on the post, detected from postText like this: up to 3 names, first every $TICKER (\\\\$[A-Za-z][A-Za-z0-9]{1,14}), then @handles in the text "
            + "(also from x.com/NAME/status links), most frequent first, skipping the user's own handle and x, i, home, intent, search, hashtag, share, status, twitter. "
            + "If there is none, take the first CamelCase word as the name. For a name shown from a handle or CamelCase, drop @, keep the part before _ or -, and for two-part CamelCase keep the first part. "
            + "Show nothing when nothing is found.";
    private static final String APICHAT = "The app has a new API chat with a built-in Agent (ApiChatScreen.kt, ApiSettingsDialog.kt). Give them a proper, creative and calm new design in the dark mint theme, "
            + "animated, with no dotted line decoration. Keep every action: the API / chats switch, providers, model and key settings, conversations, memory, token counter, txt attach, Agent on/off, agent questions and status.\\n"
            + "1) Create components/ChatAvatar.kt: two original animated characters drawn on Canvas, one for the API assistant and one for the Agent, that clearly differ. "
            + "Each idles (blink, float), looks busy while a reply is being written or the agent is working, and settles when done.\\n"
            + "2) Show the avatar beside that side's messages, in the header and in the empty state.\\n"
            + "3) Chat bubbles, typing indicator, message entry, the input bar, the Agent switch, the agent status and question panel, and the settings, chats, memory and usage dialogs all get smooth motion.";
    private static final String COMPACT = "Make the API chat small and simple.\\n"
            + "1) Keys & models dialog (image 'keys'): restyle it like the Add provider dialog (image 'addprovider'): compact rows with a small provider icon, name, status and chevron. Drop the large info card; keep the key-storage note as one small line.\\n"
            + "2) API chat header (image 'apichat') wastes space. Make it one slim bar like the Web chat header: small avatar, provider and model, then New, Chats, token count and Memory as small actions. Keep the input area compact too, so messages get most of the screen.\\n"
            + "3) The Agent avatar becomes an ORIGINAL anime girl drawn on Canvas in ChatAvatar.kt. Images 'style1' to 'style4' show only the art style wanted: dithered or ASCII shading, two or three flat tones, fine line art, in mint and dark. "
            + "Do not copy any character, face, outfit or composition from them or from any existing series. Invent her: a short asymmetric bob, a small headset with one antenna, a high collar. "
            + "She blinks and her hair drifts when idle, looks focused while working, smiles when done, and stays readable at avatar size. The API avatar stays as it is.\\n"
            + "Change only the UI and keep every action.";
    private static final String MIMI = "Make the API chat feel like a companion app, calm and tasteful. All characters are ORIGINAL, drawn by you on Canvas; images 'style1' and 'style4' show only the drawing style (flat tones, dither, fine lines). Copy no existing character.\\n"
            + "1) The Agent is now MIMI: an ordinary, friendly anime girl, 18, with normal hair and casual clothes, with no headset, antenna or robot parts. Show the name MIMI where the UI said Agent.\\n"
            + "2) Tapping MIMI's avatar opens a small popup: Name MIMI, Age 18, Role: your work partner, Personality: cheerful, calm, careful, Likes: tidy lists, rain, strawberry milk, "
            + "Good at: collecting links, preparing replies, sending files, Birthday: 14 March.\\n"
            + "3) Replace the robot avatar of each provider (ChatGPT, Claude, Gemini, Grok) with its own original anime character, clearly different in hair and colour, also in the provider menu.\\n"
            + "4) Use clearly different, readable colours for the user's bubbles, each provider's replies and MIMI's replies.\\n"
            + "5) The bottom area circled in image 'mimibar' (Agent switch plus input) is too tall: make it compact, one slim row for the switch and status and a slim input.\\n"
            + "6) The empty chat (image 'mimiempty') gets a new design: MIMI standing as a tall animated figure in the background (breathing, hair drifting, blinking), with the text 'Get your work done with MIMI' "
            + "and under it 'Ask anything, attach a file, or let the Agent work for you'. Keep the text readable over her.\\n"
            + "Put the drawings and popup in components. Change only the UI and keep every action.";
    private static final String MIMI2 = "The current MIMI drawing is too plain and stiff. Redesign her as a lively two-tone line-art anime girl with real movement. She is an ORIGINAL character: copy no existing character, poster or artwork.\\n"
            + "1) Style: fine mint line art and one flat mint fill on the dark background, like a screen-print poster. Part of her trailing hair and back dissolves into small drifting ASCII characters.\\n"
            + "2) Design: three-quarter view, a long high side ponytail and loose strands streaming in the wind, a wide cheeky grin, an oversized open jacket that flutters, and a sheathed katana at her hip.\\n"
            + "3) Animation: hair and jacket wave continuously in layers, ASCII pieces float away and reform, she blinks, sometimes winks, and the sword charm swings. Smooth curves, not stiff shapes.\\n"
            + "4) Empty API chat: she stands large on the right; the headline and subline sit on the left with a few small dots under them, fully readable.\\n"
            + "5) Use the same character for the small avatar and popup.\\n"
            + "6) Personality: MIMI is funny, a bit crazy and full of energy. Give her status lines, result messages and chat answers (when Agent is on) that voice, in short Banglish, while numbers, links and facts stay exact. "
            + "Never apply her voice to the X replies she writes for the user; those follow the user's own style. Update the popup info to match.\\n"
            + "Keep every action. Leave the provider avatars as they are.";
    private static final String HOME = "The Home screen looks good: keep its style, videos and animations, and only change what is listed.\\n"
            + "1) Hero card: remove the 'Ask anything' box and the account picker (circled in image 'homebox'). Text, exactly: 'Teach your AI your style.' then 'Get work done faster with MIMI.' "
            + "and one button 'Start now · Open chat' that does what Open chat does now.\\n"
            + "2) Telegram card: keep its text and add under it 'Or just ask MIMI. She collects the links and writes your replies.' Two buttons: 'Open Telegram' and 'Open chat'. "
            + "This 'Open chat' opens the API chat where the Agent works: call ApiStore.setApiMode(context, true), then onOpenChatTab().\\n"
            + "3) Remove the Links, Agent and History buttons (circled in image 'homebuttons').\\n"
            + "4) Add a third video card in the same style using R.raw.browse_clip (the file already exists), with its own mute button: title 'Browse anything on MEMOO', "
            + "small line 'X or any website, with ads blocked.', and a button 'Start browsing' that opens the Random tab. Add that callback to HomeScreen and wire it in MemooApp.kt.\\n"
            + "Keep every other feature working.";
    private static final String DOTS = "MIMI still does not look right. Replace her drawing completely with a dithered bitmap portrait in the style of images 'dotgirl' and 'bitmap' ('miminow' is the current look). "
            + "She stays an ORIGINAL character: take only the dot technique and mood from the references, copy no face, pose or composition.\\n"
            + "1) How to draw: paint her in smooth grey tones (soft gradients for face, long flowing hair, eyes, shoulders, jacket) into a small offscreen bitmap, about 150 x 190 pixels, "
            + "then turn it into dots with a 4x4 Bayer ordered dither. Draw lit pixels as tiny square mint dots on the dark background and scale up with no smoothing.\\n"
            + "2) Make the face the best part: well proportioned large eyes with highlights, small nose and mouth, clear hair locks. No thick outlines.\\n"
            + "3) Animate with a few cached frames: blink, hair ends drifting, a slow shimmer across the dots, an occasional grin. A sheathed sword hilt shows behind one shoulder.\\n"
            + "4) Use her for the empty API chat (large on the right, the text stays on the left and readable), the small avatar (tighter face crop) and the popup.\\n"
            + "Keep her personality, every action and the provider avatars.";
    private static final String[][] MEMOO_STEPS = {
            {"Theme, nav bar, icons", "new theme, animated bottom nav bar and matching icons.", "home1", "theme/Theme.kt components/GlassNavBar.kt components/Ui.kt MemooApp.kt"},
            {"Home", "animated home screen.", "home1 home2", "screens/HomeScreen.kt"},
            {"Agent", "animated agent accounts screen with an icon for each app.", "agent", "screens/AgentScreen.kt"},
            {"Chat box", "animated chat screen: bubbles, typing indicator, input box, send button.", "", "screens/DirectChatScreen.kt"},
            {"AI X Reply", "animated X reply screen, post preview and reply cards.", "", "screens/ReplyScreen.kt screens/PostPreviewCard.kt screens/ReplyFileCard.kt"},
            {"Links", "animated links screen.", "links", "screens/LinksScreen.kt"},
            {"TG link collect", "animated Telegram link collect screens with live progress and collected count.", "tg", "screens/TgScreen.kt screens/TgSetupsScreen.kt"},
            {"History", "animated history screen.", "history", "screens/HistoryScreen.kt"},
            {"Settings", "animated settings screen with an icon for each setting.", "set1 set2 set3 set4", "screens/SettingsScreen.kt"},
            {"Bird logo + build fix", LOGO, "header bird font", "+components/MemooLogo.kt components/LedBoard.kt screens/HomeScreen.kt screens/SettingsScreen.kt screens/LinksScreen.kt", "edit"},
            // File marks: + new, = may be returned complete, ~ read only; "app/..." is a full path
            {"Real bird, photo bubble, TG panel", BIRD, "", "=components/BirdArt.kt =components/BirdFlight.kt =components/MemooLogo.kt "
                    + "app/src/main/java/com/memoo/app/bubble/BubbleService.kt app/src/main/assets/tg_panel.js", "edit"},
            {"Info Home + Chat tab", CHAT, "chatref", "MemooApp.kt components/GlassNavBar.kt screens/DirectChatScreen.kt "
                    + "+screens/DashboardScreen.kt +screens/ChatTabScreen.kt ~screens/HomeScreen.kt ~components/MemooLogo.kt "
                    + "~app/src/main/java/com/memoo/app/bridge/ChatRunner.kt ~app/src/main/java/com/memoo/app/data/AccountEntity.kt "
                    + "~app/src/main/java/com/memoo/app/data/AccountDao.kt ~app/src/main/java/com/memoo/app/data/ChatSessionDao.kt "
                    + "~app/src/main/java/com/memoo/app/data/ChatSessionEntity.kt", "edit"},
            {"Perching bird + animated MEMOO", PERCH, "header bird", "=components/MemooLogo.kt =components/BirdArt.kt =components/BirdFlight.kt screens/HomeScreen.kt", "edit"},
            {"Folder card + folder design", FOLDER, "folders folderitem", "=screens/FolderScreen.kt ~screens/LinksScreen.kt", "edit"},
            {"Animated icons + Workflow", ICONS, "", "+components/AnimatedIcons.kt MemooApp.kt components/GlassNavBar.kt screens/SettingsScreen.kt =screens/WorkflowScreen.kt", "edit"},
            {"Lines out, aesthetic effects in", DECOR, "lines", "+components/Decor.kt components/GlassNavBar.kt screens/DashboardScreen.kt screens/HistoryScreen.kt screens/AgentScreen.kt", "edit"},
            {"Login, Profile, Telegram design", PAGES, "", "=screens/LoginScreen.kt =screens/AccountLoginScreen.kt =screens/TgAutoScreen.kt screens/SettingsScreen.kt ~components/Decor.kt", "edit"},
            {"Create + Login page", SIGNIN, "create", "=screens/OnboardingScreen.kt ~app/src/main/java/com/memoo/app/account/Account.kt ~components/Decor.kt ~screens/LoginScreen.kt", "edit"},
            {"Profile + Random design", PROFILE, "profile random", "=screens/ProfileScreen.kt =screens/RandomScreen.kt =screens/PlanScreen.kt ~components/Decor.kt", "edit"},
            {"Animated header elements", ORB, "orb", "=components/Decor.kt screens/AgentScreen.kt screens/HistoryScreen.kt", "edit"},
            {"Telegram: one card per group, time, clear", TGTIME, "sessions groupsketch", "=screens/TgAutoScreen.kt ~components/Decor.kt", "edit"},
            {"History new design + project", HISTORY, "history2", "=screens/HistoryScreen.kt ~app/src/main/java/com/memoo/app/account/Account.kt ~app/src/main/java/com/memoo/app/data/HistoryEntities.kt ~screens/ProfileScreen.kt", "edit"},
            {"API + Agent chat design, avatars", APICHAT, "", "+components/ChatAvatar.kt =screens/ApiChatScreen.kt =screens/ApiSettingsDialog.kt ~app/src/main/java/com/memoo/app/api/ApiAgent.kt ~app/src/main/java/com/memoo/app/api/ApiStore.kt", "edit"},
            {"Compact API chat, anime Agent", COMPACT, "addprovider keys apichat style1 style2 style3 style4", "=components/ChatAvatar.kt =screens/ApiChatScreen.kt =screens/ApiSettingsDialog.kt", "edit"},
            {"MIMI, anime avatars, new chat page", MIMI, "mimibar mimiempty style1 style4", "+components/Mimi.kt =components/ChatAvatar.kt =screens/ApiChatScreen.kt screens/ApiSettingsDialog.kt", "edit"},
            {"MIMI: lively redesign + fun personality", MIMI2, "", "=components/Mimi.kt =components/ChatAvatar.kt screens/ApiChatScreen.kt app/src/main/java/com/memoo/app/api/ApiAgent.kt app/src/main/java/com/memoo/app/api/ApiChat.kt", "edit"},
            {"Home: new text, buttons, Browse video card", HOME, "homebox homebuttons", "screens/HomeScreen.kt MemooApp.kt ~app/src/main/java/com/memoo/app/api/ApiStore.kt", "edit"},
            {"MIMI: dot bitmap portrait", DOTS, "miminow dotgirl bitmap", "=components/Mimi.kt =components/ChatAvatar.kt screens/ApiChatScreen.kt", "edit"}};

    // ROXSLOB work: Godot game. The live branch is godot-rewrite (main is the old web game).
    private static final String ROX_PROMPT = "You are improving ROXSLOB, a Godot 4.3 mobile multiplayer game written in GDScript. "
            + "Do NOT return whole existing files. A NEW file is returned complete in a block starting with ```gdscript followed by its exact full path. "
            + "A change to an existing file is returned in a block starting with ```edit followed by the exact full path, holding one or more parts written exactly as:\n"
            + "<<<<<<< OLD\nlines copied exactly from the file, enough to occur only once\n=======\nreplacement lines\n>>>>>>> NEW\n"
            + "GDScript is indented with tabs: keep them. The code is built and released without review, so use only valid Godot 4.3 APIs and typed code that parses. "
            + "Keep every feature, public function, signal and network message working. Do not add large assets. Return code only for the files listed below, never create any other file, and never preload a file that does not exist. Do not ask questions: if something is missing, work with what is given.\n\nThis step: ";
    private static final String ROX_BODY = "Make every character better: physics, movement and hair. This covers the local player, remote players, "
            + "the built-in blocky avatar with all its hair styles and every .glb skin.\n"
            + "1) Movement: smooth acceleration and stopping instead of instant speed, natural turning with a slight body lean, "
            + "a walk/run cycle whose stride matches the real ground speed so feet do not slide, arm swing, idle breathing, and clear jump, fall and landing poses.\n"
            + "2) Physics: snappier jump with stronger gravity while falling, short coyote time and jump buffering, stable on stairs and slopes, no jitter. "
            + "Keep the top speed and jump height about the same, and do not break flying, skating, sitting, vehicles, the dragon or partner acts.\n"
            + "3) Hair: better shape and shading, and hair that moves with walking, turning, jumping and wind (damped spring, cheap enough for low-end phones; "
            + "reuse it for all styles). Hair must not pass badly through the face or shoulders. A .glb skin with hair built into its mesh is animated only if that can be done safely.\n"
            + "Remote players must look the same as the local player.";
    private static final String[][] ROX_STEPS = {
            {"Character physics, movement, hair", ROX_BODY, "", "godot/scripts/character.gd godot/scripts/blocky.gd godot/scripts/hair.gd "
                    + "godot/scripts/player.gd godot/scripts/remote_player.gd godot/scripts/autoload/avatar_motion.gd +godot/scripts/hair_motion.gd "
                    + "~godot/scripts/sitting.gd ~godot/scripts/net_sync.gd ~godot/scripts/emotes.gd ~godot/scripts/acts.gd "
                    + "~godot/scripts/face.gd ~godot/scripts/dress.gd ~godot/scripts/character_edit.gd", "edit"},
            {"Fix overlapping game HUD", "On a phone in landscape the top HUD overlaps: the Mic and Sound buttons cover the map name and room code, and the FPS/stats text runs under them. Lay out the whole in-game HUD so nothing overlaps on 16:9 to 21:9 screens, respecting the safe area: Menu and Chat top left, Pan, Fly and Emote top right, map name and code top centre, Mic and Sound in their own row below the name, FPS stats small and clear of every button. Also check that the chat log, Drive/Ride buttons, joystick and JUMP do not collide. Do not remove any button.", "", "godot/scripts/autoload/voice.gd godot/scripts/solo.gd godot/scripts/world.gd godot/scripts/pan.gd godot/ui/map_menu.gd godot/ui/emote_menu.gd ~godot/scripts/car.gd ~godot/scripts/bike.gd", "edit"},
            {"Bigger river across the whole map", "Make the river much wider (about twice or more) and let it run across the whole map from edge to edge, with natural bends and sand banks. Bridges must be long enough to reach both banks and stay walkable and drivable. Nothing (roads, houses, map zones, spawn point, trees, grass, lamps) may end up in the water. The minimap or map drawing shows the new width.", "", "godot/scripts/landscape.gd godot/scripts/wilderness.gd godot/scripts/grass.gd godot/scripts/grass_far.gd godot/scripts/roads.gd ~godot/scripts/zone.gd ~godot/scripts/maps.gd ~godot/scripts/world.gd ~godot/scripts/map_kit.gd", "edit"},
            {"Gerstner waves and a floating boat", "Make the water look realistic, borrowing ideas from the MIT-licensed project Aureliengmz/clearwater (credit it in a shader comment): Fresnel sky reflection, light absorption that removes red first so colour shifts from clear turquoise to deep blue, small scrolling ripple normals, a sharp sun glint and cheap moving caustic lines in the shallows. Do not use its FFT ocean or float render targets: they are too heavy for low-end phones. Move the river water with Gerstner waves in a vertex shader, cheap enough for low-end phones, and float a boat on them. The CPU uses the same wave formula so the boat rises and tilts exactly with the water. The player can get in the boat, steer it along the river with the stick and get out on a bank (same button style as the car). The ground is flat and not dug out, so keep the surface and wave height such that the ground never shows through and bridges are not covered.", "", "godot/scripts/landscape.gd godot/scripts/world.gd +godot/scripts/water.gd +godot/scripts/boat.gd +godot/shaders/water.gdshader ~godot/scripts/car.gd ~godot/scripts/player.gd ~godot/scripts/vehicles.gd godot/scripts/river.gd", "edit"},
            {"Depth fade water colour", "Add depth fade to the river colour: clear and light near the shore, dark blue in the deep middle, with a soft foam edge. There is no real river bed, so take the depth from the distance to the bank (UV or vertex data), not from a depth texture.", "", "godot/scripts/water.gd godot/scripts/landscape.gd ~godot/scripts/boat.gd godot/shaders/water.gdshader godot/scripts/river.gd", "edit"},
            {"Wind sway for reeds and trees", "Add reeds along both river banks (MultiMesh, low-poly, not on bridges) and make reeds and all trees sway with the wind in a vertex shader, trunks staying planted. Use one shared wind direction and gust strength.", "", "godot/scripts/wind.gd godot/scripts/foliage.gd godot/scripts/oak_leaves.gd godot/scripts/wilderness.gd godot/scripts/landscape.gd +godot/scripts/reeds.gd godot/scripts/river.gd", "edit"},
            {"Night bioluminescence on the water", "At night the water glows blue-green where it moves: on wave crests, along the shore and in the wake of the boat and of a player or car in the water. It fades in and out with the day/night cycle and is invisible by day.", "", "godot/scripts/water.gd godot/scripts/boat.gd godot/scripts/world.gd ~godot/scripts/sky_cycle.gd ~godot/scripts/player.gd ~godot/scripts/landscape.gd godot/shaders/water.gdshader godot/scripts/river.gd", "edit"},
            {"A second car: smooth supercar", "Add another drivable car beside the existing one, keeping the existing car. Build its body in code as a real sleek supercar: start from a low-poly stack of boxes and smooth it with subdivision surfaces (do the subdivision once at load, keep the triangle count phone friendly). Glossy paint, dark glass, headlights, tail lights, four wheels that spin and steer. It can be driven like the first car and other players see it correctly online.", "", "godot/scripts/world.gd godot/scripts/car.gd godot/scripts/remote_player.gd godot/scripts/net_sync.gd godot/scripts/vehicles.gd +godot/scripts/supercar.gd ~godot/scripts/player.gd ~godot/scripts/bike.gd godot/scripts/river.gd", "edit"}};

    static String[][] STEPS = MEMOO_STEPS;
    private static boolean rox;
    private static String doneKey = "done";

    // Each work keeps its own repo, steps and progress. Never changes while a step is running.
    static synchronized void select(boolean roxslob) {
        if (running) return;
        rox = roxslob;
        REPO = "/repos/asaddamorche365-eng/" + (rox ? "ROXSLRB" : "x-reply-apk");
        UI = rox ? "godot/" : "app/src/main/java/com/memoo/app/ui/";
        BRANCH = rox ? "godot-rewrite" : "zcode-changes";
        STEPS = rox ? ROX_STEPS : MEMOO_STEPS;
        doneKey = rox ? "done_rox" : "done";
        status = "Ready";
    }

    static boolean rox() { return rox; }
    static String doneKey() { return doneKey; }
    private static String tmp(String kind, int index) { return (rox ? "rox_" : "") + kind + index + ".txt"; }

    static volatile boolean running, stopping;
    static volatile String status = "Ready";
    private static volatile HttpURLConnection live;

    static void stop() {
        stopping = true;
        status = "Thamano hocche...";
        HttpURLConnection c = live;
        if (c != null) new Thread(c::disconnect).start();
    }

    static synchronized void start(Context context) {
        if (running) return;
        running = true;
        stopping = false;
        Context app = context.getApplicationContext();
        new Thread(() -> {
            SharedPreferences p = app.getSharedPreferences("chat", Context.MODE_PRIVATE);
            try {
                status = "Repo ready korchi...";
                branch(p);
                for (int i = 0; i < STEPS.length && !stopping; i++) {
                    if ((p.getInt(doneKey, 0) & 1 << i) != 0) continue;
                    boolean ok;
                    for (int attempt = 1; ; attempt++) {
                        try {
                            ok = step(app, p, i);
                            break;
                        } catch (IOException e) {
                            // HTTP errors and bad replies start with other text; only retry a lost connection
                            boolean lost = e instanceof SocketException || e instanceof SocketTimeoutException
                                    || e instanceof UnknownHostException || e instanceof javax.net.ssl.SSLException;
                            if (!lost || stopping || attempt >= 3) throw e;
                            status = "Net kete geche, abar try korchi...";
                            Thread.sleep(10000);
                        }
                    }
                    if (!ok) return;
                    p.edit().putInt(doneKey, p.getInt(doneKey, 0) | 1 << i).commit();
                    // Stop after every step so the files can be reviewed first
                    if (p.getInt(doneKey, 0) != (1 << STEPS.length) - 1) {
                        status = "✓ " + STEPS[i][0] + " shesh. File dekho, tarpor Next chapo.";
                        return;
                    }
                }
                status = stopping ? "Thamano hoyeche. Start chaple ekhan theke cholbe." : "✓ Sob shesh. Commit: " + BRANCH + " branch";
            } catch (Exception e) {
                status = stopping ? "Thamano hoyeche." : "❌ " + e.getMessage();
            } finally {
                live = null;
                running = false;
            }
        }).start();
    }

    // Work branch is made from main, or brought up to date with main
    private static void branch(SharedPreferences p) throws Exception {
        try {
            api(p, REPO + "/git/ref/heads/" + BRANCH, null);
        } catch (IOException e) {
            if (!String.valueOf(e.getMessage()).startsWith("404")) throw e;
            String sha = new JSONObject(api(p, REPO + "/git/ref/heads/main", null)).getJSONObject("object").getString("sha");
            api(p, REPO + "/git/refs", new JSONObject().put("ref", "refs/heads/" + BRANCH).put("sha", sha));
            return;
        }
        // The Godot branch is the live one: the old web main must never be merged into it
        if (!rox) api(p, REPO + "/merges", new JSONObject().put("base", BRANCH).put("head", "main"));
    }

    private static String path(String entry) {
        String f = entry.replaceFirst("^[+=~]", "");
        return f.startsWith("app/") || f.startsWith("godot/") ? f : UI + f;
    }

    // Paths of a step's files; mark "" = all files the step may change
    private static List<String> marked(int index, String mark) {
        List<String> paths = new ArrayList<>();
        for (String f : STEPS[index][3].split(" "))
            if (mark.isEmpty() ? !f.startsWith("~") : f.startsWith(mark)) paths.add(path(f));
        return paths;
    }

    static List<String> files(int index) { return marked(index, ""); }

    static String code(SharedPreferences p, String path) throws IOException { return api(p, REPO + "/contents/" + path + "?ref=" + BRANCH, null); }

    private static boolean step(Context app, SharedPreferences p, int index) throws Exception {
        String[] s = STEPS[index];
        String label = (index + 1) + "/" + STEPS.length + " " + s[0];
        status = label + ": file porchi...";
        boolean edit = s.length > 4;
        List<String> paths = files(index);
        // Later steps see the new theme but may not rewrite it
        List<String> readOnly = marked(index, "~");
        if (!rox && index > 0) readOnly.add(UI + "theme/Theme.kt");
        List<String> fresh = marked(index, "+");
        List<String> all = new ArrayList<>(paths);
        all.addAll(readOnly);
        Map<String, String> old = new HashMap<>();
        StringBuilder text = new StringBuilder((rox ? ROX_PROMPT : edit ? EDIT_PROMPT : PROMPT) + s[1] + "\n\n");
        for (String path : marked(index, "="))
            text.append("You may return this file complete instead of as edits: ").append(path).append('\n');
        // Files whose edits did not apply last time are asked for complete
        File retry = new File(app.getFilesDir(), tmp("whole_", index));
        if (retry.exists())
            for (String path : new String(all(new FileInputStream(retry)), StandardCharsets.UTF_8).split("\n"))
                text.append("Return this file COMPLETE in a ```kotlin block, do not use edit blocks for it: ").append(path).append('\n');
        for (String path : all) {
            String code;
            try { code = code(p, path); }
            catch (IOException e) {
                if (String.valueOf(e.getMessage()).startsWith("404") && (fresh.contains(path) || marked(index, "=").contains(path))) continue;
                throw e;
            }
            old.put(path, code);
            text.append("File").append(readOnly.contains(path) ? " (read only)" : "").append(": ").append(path).append("\n````\n").append(code).append("\n````\n\n");
        }
        JSONArray content = new JSONArray().put(new JSONObject().put("type", "text").put("text", text.toString()));
        long estimate = text.length() / 3;
        for (String shot : s[2].split(" ")) {
            if (shot.isEmpty()) continue;
            content.put(new JSONObject().put("type", "text").put("text", "Image '" + shot + "':"));
            byte[] jpg = bytes(p, REPO + "/contents/design/ss/" + shot + ".jpg?ref=memoo-design");
            content.put(new JSONObject().put("type", "image_url").put("image_url",
                    new JSONObject().put("url", "data:image/jpeg;base64," + Base64.encodeToString(jpg, Base64.NO_WRAP))));
            estimate += 3000;
        }
        // partial: reply that was cut off. ready: full reply that is not committed yet
        File partial = new File(app.getFilesDir(), tmp("partial_", index));
        File ready = new File(app.getFilesDir(), tmp("ready_", index));
        if (ready.exists()) return commit(app, p, index, label, paths, old, new String(all(new FileInputStream(ready)), StandardCharsets.UTF_8), ready);
        String prior = partial.exists() ? new String(all(new FileInputStream(partial)), StandardCharsets.UTF_8) : "";
        prior = prior.substring(0, prior.lastIndexOf('\n') + 1);
        save(partial, prior, false);
        estimate += prior.length() / 3;
        long room = Math.min(64000, Budget.left(app) - estimate);
        if (room < 16000) {
            status = "Ajker token limit shesh. Sokal 6 tar por Start, ba Force start.";
            return false;
        }
        if (stopping) return false;
        JSONArray messages = new JSONArray().put(new JSONObject().put("role", "user").put("content", content));
        if (!prior.isEmpty()) {
            messages.put(new JSONObject().put("role", "assistant").put("content", prior));
            messages.put(new JSONObject().put("role", "user").put("content",
                    "Your reply was cut off. Continue from exactly the next line. Repeat nothing, add no introduction and do not reopen the current code block."));
        }
        String body = new JSONObject().put("model", p.getString("astra", "gpt-6.3-astra")).put("stream", true)
                .put("stream_options", new JSONObject().put("include_usage", true)).put("max_completion_tokens", room)
                .put("messages", messages).toString();

        status = label + (prior.isEmpty() ? ": AI vabche..." : ": ager jayga theke likhche...");
        StringBuilder answer = new StringBuilder(prior);
        String finish = "";
        long used = 0;
        try {
            HttpURLConnection c = (HttpURLConnection) new URL("https://api.openai.com/v1/chat/completions").openConnection();
            c.setConnectTimeout(20000);
            c.setReadTimeout(900000);
            c.setRequestProperty("Authorization", "Bearer " + p.getString("key", ""));
            live = c;
            write(c, body);
            try (BufferedReader r = new BufferedReader(new InputStreamReader(open(c), StandardCharsets.UTF_8))) {
                for (String line; !stopping && (line = r.readLine()) != null; ) {
                    if (!line.startsWith("data:")) continue;
                    String data = line.substring(5).trim();
                    if (data.equals("[DONE]")) break;
                    JSONObject chunk = new JSONObject(data);
                    JSONObject u = chunk.optJSONObject("usage");
                    if (u != null) used = u.optLong("prompt_tokens") + u.optLong("completion_tokens");
                    JSONArray choices = chunk.optJSONArray("choices");
                    if (choices == null || choices.length() == 0) continue;
                    JSONObject choice = choices.getJSONObject(0);
                    if (!choice.isNull("finish_reason")) finish = choice.getString("finish_reason");
                    JSONObject delta = choice.optJSONObject("delta");
                    if (delta != null && !delta.isNull("content")) {
                        answer.append(delta.getString("content"));
                        save(partial, delta.getString("content"), true);
                        status = label + ": code likhche (" + answer.length() / 1000 + "k)";
                    }
                }
            }
        } catch (Exception e) {
            // A request that was accepted is billed even if the reply is cut off
            Budget.add(app, answer.length() > prior.length() ? estimate + (answer.length() - prior.length()) / 3 : 0);
            throw e;
        }
        Budget.add(app, used > 0 ? used : estimate + (answer.length() - prior.length()) / 3);
        if (stopping) return false;
        if (!finish.equals("stop")) throw new IOException(s[0] + ": reply puro ashe ni. Start chaple baki ta likhbe.");
        if (!partial.renameTo(ready)) throw new IOException("Reply save hoyni");
        return commit(app, p, index, label, paths, old, answer.toString(), ready);
    }

    private static void save(File f, String text, boolean append) throws IOException {
        try (OutputStream o = new FileOutputStream(f, append)) { o.write(text.getBytes(StandardCharsets.UTF_8)); }
    }

    private static boolean commit(Context app, SharedPreferences p, int index, String label, List<String> paths, Map<String, String> old,
                                  String answer, File ready) throws Exception {
        String[] s = STEPS[index];
        List<String> whole = new ArrayList<>(marked(index, "="));
        File retry = new File(app.getFilesDir(), tmp("whole_", index));
        if (retry.exists()) whole.addAll(Arrays.asList(new String(all(new FileInputStream(retry)), StandardCharsets.UTF_8).split("\n")));

        JSONArray items = new JSONArray();
        Matcher m = Pattern.compile("(?ms)^(`{3,})(\\w*)[ \\t]+(\\S+)[ \\t]*\\n(.*?)^\\1[ \\t]*$").matcher(answer);
        Map<String, String> changed = new LinkedHashMap<>();
        while (m.find()) {
            String path = m.group(3), code = m.group(4);
            if (!paths.contains(path)) {
                for (String known : paths) if (known.endsWith("/" + path)) path = known;
                // A dropped script leaves the game referring to a file that does not exist: commit nothing
                if (rox && !paths.contains(path) && (path.endsWith(".gd") || path.endsWith(".gdshader"))) {
                    ready.delete();
                    throw new IOException(s[0] + ": AI list-er baire file dise (" + path + "), commit hoyni. Start chaple abar.");
                }
                if (!paths.contains(path)) continue;
            }
            String now = changed.containsKey(path) ? changed.get(path) : old.get(path);
            if (s.length > 4 && m.group(2).equals("edit")) {
                Matcher e = Pattern.compile("(?ms)^<<<<<<< ?\\w*\\n(.*?)^=======\\n(.*?)^>>>>>>> ?\\w*$\\n?").matcher(code);
                while (e.find()) {
                    int[] at = find(now, e.group(1));
                    if (at == null) {
                        ready.delete();
                        save(retry, path + "\n", true);
                        throw new IOException(s[0] + ": " + path.substring(path.lastIndexOf('/') + 1) + " er edit mile ni, commit hoyni. Start chaple abar.");
                    }
                    now = now.substring(0, at[0]) + e.group(2) + now.substring(at[1]);
                    changed.put(path, now);
                }
            } else {
                // Edit steps may only send a whole file when it is new or marked "="
                                if (now != null && code.length() < now.length() / 2) { ready.delete(); throw new IOException(s[0] + ": file onek chhoto ashche, commit hoyni."); }
                changed.put(path, code);
            }
        }
        for (Map.Entry<String, String> f : changed.entrySet())
            items.put(new JSONObject().put("path", f.getKey()).put("mode", "100644").put("type", "blob").put("content", f.getValue()));
        if (items.length() == 0) {
            ready.delete();
            throw new IOException(s[0] + ": kono file ashe ni. AI bolche: " + answer.substring(0, Math.min(200, answer.length())));
        }
        status = label + ": commit korchi...";
        String git = REPO + "/git/";
        String head = new JSONObject(api(p, git + "ref/heads/" + BRANCH, null)).getJSONObject("object").getString("sha");
        String base = new JSONObject(api(p, git + "commits/" + head, null)).getJSONObject("tree").getString("sha");
        String tree = new JSONObject(api(p, git + "trees", new JSONObject().put("base_tree", base).put("tree", items))).getString("sha");
        String commit = new JSONObject(api(p, git + "commits", new JSONObject().put("message", rox ? "godot: " + s[0] + " (Z Code) [build]" : "New UI: " + s[0])
                .put("tree", tree).put("parents", new JSONArray().put(head)))).getString("sha");
        HttpURLConnection c = github(p, git + "refs/heads/" + BRANCH);
        c.setRequestMethod("PATCH");
        write(c, new JSONObject().put("sha", commit).toString());
        open(c).close();
        ready.delete();
        retry.delete();
        return true;
    }

    // Where the old lines occur exactly once, ignoring indentation and trailing spaces. {start, end} or null
    private static int[] find(String text, String old) {
        if (text == null) return null;
        String[] have = text.split("(?<=\n)"), want = old.split("(?<=\n)");
        int[] found = null;
        int offset = 0;
        for (int i = 0; i + want.length <= have.length; offset += have[i++].length()) {
            int j = 0, length = 0;
            while (j < want.length && have[i + j].trim().equals(want[j].trim())) length += have[i + j++].length();
            if (j < want.length) continue;
            if (found != null) return null;
            found = new int[]{offset, offset + length};
        }
        return found;
    }

    private static HttpURLConnection github(SharedPreferences p, String path) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL("https://api.github.com" + path).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(60000);
        c.setRequestProperty("Authorization", "Bearer " + p.getString("token", ""));
        c.setRequestProperty("Accept", path.contains("/contents/") ? "application/vnd.github.raw+json" : "application/vnd.github+json");
        return c;
    }

    // GET when send is null, otherwise POST
    private static String api(SharedPreferences p, String path, JSONObject send) throws IOException {
        if (send == null) return new String(bytes(p, path), StandardCharsets.UTF_8);
        HttpURLConnection c = github(p, path);
        write(c, send.toString());
        return new String(all(open(c)), StandardCharsets.UTF_8);
    }

    private static byte[] bytes(SharedPreferences p, String path) throws IOException { return all(open(github(p, path))); }

    private static byte[] all(InputStream in) throws IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = i.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    private static void write(HttpURLConnection c, String json) throws IOException {
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream o = c.getOutputStream()) { o.write(json.getBytes(StandardCharsets.UTF_8)); }
    }

    private static InputStream open(HttpURLConnection c) throws IOException {
        int code = c.getResponseCode();
        if (code < 300) return c.getInputStream();
        InputStream err = c.getErrorStream();
        String why = err == null ? "" : new String(all(err), StandardCharsets.UTF_8);
        throw new IOException(code + ": " + c.getURL().getHost() + " " + why.substring(0, Math.min(400, why.length())));
    }
}

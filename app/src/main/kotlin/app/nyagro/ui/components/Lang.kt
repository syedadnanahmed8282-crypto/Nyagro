package app.nyagro.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The app's language. Titles, buttons, tab names and the Settings screen are translated through this table.
 * A text that is not in the table stays in English, so nothing ever goes missing. More screens join the table
 * as they are redesigned.
 */
object Lang {
    var bengali by mutableStateOf(false)

    fun t(text: String): String = if (bengali) (Bengali[text] ?: text) else text

    private val Bengali: Map<String, String> = mapOf(
        // tabs and titles
        "Home" to "হোম", "Files" to "ফাইল", "Cloud" to "ক্লাউড", "Search" to "খুঁজুন", "Tools" to "টুলস",
        "Settings" to "সেটিংস", "Transfers" to "ট্রান্সফার", "People" to "মানুষ", "Notes" to "নোট",
        // buttons
        "Cancel" to "বাতিল", "Close" to "বন্ধ", "Apply" to "প্রয়োগ", "Continue" to "চালিয়ে যান", "Unlock" to "খুলুন",
        "Save PIN" to "PIN সংরক্ষণ", "Back to Nyagro" to "Nyagro-তে ফিরুন", "Check key" to "কী যাচাই",
        "Use my recovery key" to "আমার রিকভারি কী ব্যবহার করুন", "Try again" to "আবার চেষ্টা", "Upload" to "আপলোড",
        // settings sections and rows
        "Appearance" to "চেহারা", "Security" to "নিরাপত্তা", "Transfers" to "ট্রান্সফার", "Storage" to "স্টোরেজ", "About" to "পরিচিতি",
        "Theme" to "থিম", "Nyagro has one light theme for now" to "এখন Nyagro-তে একটাই হালকা থিম", "Light" to "হালকা",
        "Language" to "ভাষা", "Choose the language of the app" to "অ্যাপের ভাষা বাছুন", "English" to "English", "Bengali" to "বাংলা",
        "App lock" to "অ্যাপ লক", "Ask for your app PIN when you come back" to "ফিরে এলে অ্যাপ PIN চাইবে",
        "Set app PIN" to "অ্যাপ PIN দিন", "Set" to "দিন",
        "A PIN of 4 to 8 digits, only for this app" to "৪ থেকে ৮ ডিজিটের PIN, শুধু এই অ্যাপের জন্য",
        "Biometric unlock" to "ফিঙ্গারপ্রিন্টে খোলা", "Use your fingerprint instead of typing the PIN" to "PIN লেখার বদলে ফিঙ্গারপ্রিন্ট ব্যবহার করুন",
        "Auto-lock" to "অটো-লক", "Ask for the PIN after you leave the app" to "অ্যাপ ছাড়ার পর PIN চাইবে",
        "Immediately" to "সাথে সাথে", "After 1 minute" to "১ মিনিট পরে", "After 5 minutes" to "৫ মিনিট পরে", "After 15 minutes" to "১৫ মিনিট পরে",
        "Reset app PIN" to "অ্যাপ PIN রিসেট", "Needs your recovery key" to "রিকভারি কী লাগবে", "Reset" to "রিসেট",
        "Block screenshots" to "স্ক্রিনশট বন্ধ", "Hide Nyagro in the app switcher and stop screenshots" to "অ্যাপ সুইচারে Nyagro লুকাবে, স্ক্রিনশট নেওয়া যাবে না",
        "Private vault" to "প্রাইভেট ভল্ট", "Hidden files behind your own PIN or password" to "আপনার নিজের PIN বা পাসওয়ার্ডের পেছনে লুকানো ফাইল",
        "Fingerprint for vault" to "ভল্টে ফিঙ্গারপ্রিন্ট", "Open the vault with your fingerprint or the PIN" to "ফিঙ্গারপ্রিন্ট বা PIN দিয়ে ভল্ট খুলুন",
        "Unlocked" to "খোলা", "Locked" to "বন্ধ", "Not set" to "দেওয়া হয়নি",
        "Change vault lock" to "ভল্টের লক বদলান", "Choose a new PIN or password" to "নতুন PIN বা পাসওয়ার্ড বাছুন", "Change" to "বদলান",
        "Check my recovery key" to "আমার রিকভারি কী যাচাই", "Make sure the key you saved really works" to "আপনার রাখা কী সত্যিই কাজ করে কি না দেখুন", "Check" to "যাচাই",
        "Recovery key" to "রিকভারি কী", "Needed to restore your files on a new phone" to "নতুন ফোনে ফাইল ফিরে পেতে লাগবে", "Create new" to "নতুন বানান",
        "Encryption" to "এনক্রিপশন", "Applied on this phone before upload" to "আপলোডের আগে এই ফোনেই করা হয়",
        "Upload on Wi-Fi only" to "শুধু Wi-Fi-তে আপলোড", "Wait for Wi-Fi before uploading or saving" to "আপলোড বা সেভের আগে Wi-Fi-র জন্য অপেক্ষা",
        "Upload only while charging" to "শুধু চার্জে থাকলে আপলোড", "Big transfers wait until you plug in" to "বড় ট্রান্সফার চার্জারে লাগানো পর্যন্ত অপেক্ষা করবে",
        "Your files" to "আপনার ফাইল", "Stored in your private channel" to "আপনার প্রাইভেট চ্যানেলে রাখা আছে", "None yet" to "এখনো কিছু নেই",
        "Private channel" to "প্রাইভেট চ্যানেল", "Where the encrypted parts live" to "এনক্রিপ্ট করা অংশগুলো যেখানে থাকে",
        "Ready" to "প্রস্তুত", "Checking" to "দেখা হচ্ছে", "Waiting" to "অপেক্ষায়", "Problem" to "সমস্যা",
        "Clear cache" to "ক্যাশ মুছুন", "Temporary copies and saved previews. Your files stay safe." to "সাময়িক কপি আর প্রিভিউ। আপনার ফাইল নিরাপদ থাকবে।",
        "Rebuild file list" to "ফাইল তালিকা আবার বানান", "Run" to "চালান",
        "Save downloads to" to "ডাউনলোড সেভ হবে", "Internal storage" to "ইন্টারনাল স্টোরেজ", "SD card" to "SD কার্ড", "Internal" to "ইন্টারনাল",
        "Hidden items" to "লুকানো আইটেম", "Files and people you hid" to "যেসব ফাইল ও মানুষ লুকিয়েছেন",
        "About Nyagro" to "Nyagro পরিচিতি", "Privacy policy" to "গোপনীয়তা নীতি", "What Nyagro does with your data" to "আপনার তথ্য নিয়ে Nyagro কী করে",
        "Read" to "পড়ুন", "Contact support" to "সাপোর্টে যোগাযোগ", "Write to the developer" to "ডেভেলপারকে লিখুন", "Email" to "ইমেইল",
        // lock screen
        "Welcome back" to "স্বাগতম", "Enter your PIN to unlock Nyagro" to "Nyagro খুলতে PIN দিন",
        "Touch the sensor or enter your PIN" to "সেন্সরে আঙুল দিন বা PIN লিখুন", "Too many wrong tries." to "অনেকবার ভুল হয়েছে।",
        "Forgot PIN?" to "PIN ভুলে গেছেন?", "Use fingerprint" to "ফিঙ্গারপ্রিন্ট ব্যবহার করুন",
        "Create app PIN" to "অ্যাপ PIN বানান", "Choose 4 to 8 digits" to "৪ থেকে ৮ ডিজিট বাছুন",
        "Repeat app PIN" to "অ্যাপ PIN আবার লিখুন", "Enter the same 4 to 8 digits again" to "একই ৪ থেকে ৮ ডিজিট আবার লিখুন",
        "App PIN saved" to "অ্যাপ PIN সংরক্ষিত", "Forgot your PIN?" to "PIN ভুলে গেছেন?", "Nyagro cannot reset your PIN" to "Nyagro আপনার PIN রিসেট করতে পারে না",
        "Reset" to "রিসেট",
        // file menu
        "Open" to "খুলুন", "Save to phone" to "ফোনে সেভ", "Move" to "সরান", "Rename" to "নাম বদল", "Add to Starred" to "স্টারে যোগ", "Remove from Starred" to "স্টার থেকে সরান",
        "Move to private vault" to "প্রাইভেট ভল্টে নিন", "Properties" to "বিবরণ", "Move to Trash" to "ট্র্যাশে নিন", "Hide" to "লুকান", "Show" to "দেখান",
        "Keep it out of sight" to "চোখের আড়ালে রাখুন",
        // save-to problems
        "Could not save to SD card" to "SD কার্ডে সেভ করা গেল না", "Not enough space on SD card" to "SD কার্ডে জায়গা নেই",
        "Not enough space on this phone" to "ফোনে জায়গা নেই", "Save to internal storage" to "ইন্টারনাল স্টোরেজে সেভ করুন",
    )
}

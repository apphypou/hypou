import { Capacitor, registerPlugin } from "@capacitor/core";

const reminderKey = "hypou:disable-pending-resume";
export const pendingOfferKey = "hypou:pending-like-item";

interface AndroidProposalReminder {
  read(): Promise<{ disabled?: boolean }>;
  write(options: { disabled: boolean }): Promise<void>;
}

const isAndroid = () => Capacitor.isNativePlatform() && Capacitor.getPlatform() === "android";
let nativeReminder: AndroidProposalReminder | undefined;
const androidReminder = () => nativeReminder ??= registerPlugin<AndroidProposalReminder>("HypouProposalReminder");

export async function readProposalReminderDisabled(): Promise<boolean> {
  if (isAndroid()) {
    const { disabled } = await androidReminder().read();
    if (disabled !== undefined) return disabled;
  }
  return localStorage.getItem(reminderKey) === "1";
}

export async function writeProposalReminderDisabled(disabled: boolean): Promise<void> {
  if (isAndroid()) {
    await androidReminder().write({ disabled });
  } else if (disabled) {
    localStorage.setItem(reminderKey, "1");
  } else {
    localStorage.removeItem(reminderKey);
  }
}

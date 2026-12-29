package de.rollo.rookcompanion;
final class PingFeedback {
 static String label(String state){
  if("sent".equals(state))return "Ping sent to your Dot";
  if("disabled".equals(state))return "Enable ping on the PC bridge first";
  if("needs_chat".equals(state))return "Open the selected Dot chat on the PC";
  if("draft_present".equals(state))return "Ping cancelled: desktop draft is not empty";
  if("pc_in_use".equals(state))return "PC input is active; try again when idle";
  if("not_supported".equals(state))return "Desktop composer couldn't accept a ping";
  if("cooldown".equals(state))return "Wait before pinging again";
  if("expired".equals(state))return "Ping expired without sending";
  return "Ping not confirmed; check ChatGPT and clear any leftover refresh draft before retrying";
 }
}

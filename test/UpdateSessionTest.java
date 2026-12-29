package de.rollo.rookcompanion;
final class UpdateSessionTest {
 public static void main(String[] args){
  UpdateSession<Object> session=new UpdateSession<>();
  Object release=new Object();
  assert session.beginCheck();
  assert !session.beginCheck()&&!session.beginDownload(release);
  session.clear();assert session.phase()==UpdateSession.Phase.CHECKING;
  session.checked(release);assert session.phase()==UpdateSession.Phase.AVAILABLE&&session.release()==release;
  assert !session.beginDownload(new Object());
  assert session.beginDownload(release);
  // A newly resumed settings Activity observes the same running job.
  assert session.busy()&&!session.beginDownload(release)&&!session.beginCheck();
  session.clear();assert session.phase()==UpdateSession.Phase.DOWNLOADING;
  session.downloaded();assert session.phase()==UpdateSession.Phase.READY;
  assert !session.beginCheck();session.clear();assert session.phase()==UpdateSession.Phase.IDLE;
  assert session.beginCheck();session.failed("network");assert session.phase()==UpdateSession.Phase.FAILED&&session.error().equals("network");
  session.clear();assert session.beginCheck();session.checked(null);assert session.phase()==UpdateSession.Phase.UP_TO_DATE;
  session.clear();assert session.phase()==UpdateSession.Phase.IDLE;
  System.out.println("Update session lifecycle, duplicate-job and result retention checks passed");
 }
}

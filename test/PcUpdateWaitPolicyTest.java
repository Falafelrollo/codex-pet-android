package de.rollo.rookcompanion;
final class PcUpdateWaitPolicyTest {
 public static void main(String[] args)throws Exception{
  long[] time={0};int[] polls={0};
  String result=PcUpdateWaitPolicy.await(()->{polls[0]++;if(time[0]<4000)throw new java.io.IOException("bridge restarting");return time[0]>=8000?"installed":"processing";},()->time[0],ms->time[0]+=ms,s->s.equals("installed"),10000);
  assert result.equals("installed")&&polls[0]==8;
  time[0]=0;
  assert PcUpdateWaitPolicy.await(()->"processing",()->time[0],ms->time[0]+=ms,s->s.equals("installed"),6500)==null;
  assert time[0]==6500;
  time[0]=0;
  assert PcUpdateWaitPolicy.await(()->"busy",()->time[0],ms->time[0]+=ms,s->s.equals("busy"),10000).equals("busy");
  assert time[0]==1000;
  System.out.println("PC updater bounded polling, restart recovery and terminal-state checks passed");
 }
}

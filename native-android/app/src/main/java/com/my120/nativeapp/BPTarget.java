package com.my120.nativeapp;
final class BPTarget {
 final int sys,dia; final boolean prescribed;
 BPTarget(int s,int d){prescribed=s>d&&d>0;sys=prescribed?s:120;dia=prescribed?d:80;}
 String reference(){return (prescribed?"Doctor-prescribed target ≤ ":"Standard normal reference < ")+sys+"/"+dia+" mmHg";}
 String assess(double s,double d){if(s>180||d>120)return "Severely high warning";if(s<90||d<60)return "Low BP warning";if(prescribed){if(s>sys||d>dia)return "Above target";if(s==sys||d==dia)return "At target";return "Within target";}return s<sys&&d<dia?"Within normal reference":"Above normal reference";}
 boolean meets(double s,double d){String a=assess(s,d);return a.equals("Within target")||a.equals("At target")||a.equals("Within normal reference");}
 static String clinical(double s,double d){if(s>180||d>120)return "Severely high";if(s>=140||d>=90)return "Stage 2";if(s>=130||d>=80)return "Stage 1";if(s<90||d<60)return "Low component";return s>=120?"Elevated":"Normal";}
}

package com.sangram.splitcircle;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Build;
import android.view.WindowInsets;
import android.graphics.Insets;
import android.provider.ContactsContract;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.SecureRandom;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int PICK_CONTACT = 42;
    private static final String APP_DOWNLOAD_URL = "https://play.google.com/store/apps/details?id=" + BuildConfig.APPLICATION_ID;
    private static final String API_KEY = "AIzaSyCZhiH4nlvfcDwHPyqZ_9D9awtv0B7DxTo";
    private static final String PROJECT_ID = "splitcircle-ca1c8";
    private static final String AUTH_BASE = "https://identitytoolkit.googleapis.com/v1/accounts:";
    private static final String TOKEN_URL = "https://securetoken.googleapis.com/v1/token?key=" + API_KEY;
    private static final String DB = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";
    private static final int GREEN = Color.rgb(22, 125, 104);
    private static final int DARK = Color.rgb(25, 45, 41);
    private static final int MUTED = Color.rgb(96, 112, 108);
    private static final int BG = Color.rgb(244, 247, 246);

    private final NumberFormat money = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
    private final List<Member> members = new ArrayList<Member>();
    private final List<Expense> expenses = new ArrayList<Expense>();
    private LinearLayout content;
    private String idToken = "", refreshToken = "", userId = "", userName = "";
    private String groupId = "", groupName = "";

    static class Member { String id, name, email; }
    static class Expense {
        String id, title, payerId, payerName, date;
        long amountPaise, createdAt;
        List<String> participantIds = new ArrayList<String>();
        List<String> participantNames = new ArrayList<String>();
    }
    interface ResultCallback { void done(String result, Exception error); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state); loadSession();
        if (refreshToken.length() > 0) refreshSession(); else showAuth();
    }

    private android.content.SharedPreferences prefs() { return getSharedPreferences("splitcircle_cloud", MODE_PRIVATE); }
    private void loadSession() {
        idToken=prefs().getString("idToken",""); refreshToken=prefs().getString("refreshToken","");
        userId=prefs().getString("userId",""); userName=prefs().getString("userName","");
        groupId=prefs().getString("groupId",""); groupName=prefs().getString("groupName","");
    }
    private void saveSession() {
        prefs().edit().putString("idToken",idToken).putString("refreshToken",refreshToken).putString("userId",userId)
                .putString("userName",userName).putString("groupId",groupId).putString("groupName",groupName).apply();
    }
    private void clearSession() { idToken=refreshToken=userId=userName=groupId=groupName=""; members.clear(); expenses.clear(); prefs().edit().clear().apply(); }

    private TextView text(String value,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setPadding(dp(4),dp(6),dp(4),dp(6));if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    private Button button(String label){Button b=new Button(this);b.setText(label);b.setTextColor(Color.WHITE);b.setTextSize(15);b.setAllCaps(false);b.setBackgroundColor(GREEN);b.setPadding(dp(10),dp(5),dp(10),dp(5));return b;}
    private Button plainButton(String label){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextColor(GREEN);b.setTextSize(15);b.setBackgroundColor(Color.TRANSPARENT);return b;}
    private void page(String title,String subtitle){LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);LinearLayout bar=new LinearLayout(this);bar.setOrientation(LinearLayout.VERTICAL);bar.setPadding(dp(20),dp(18),dp(20),dp(16));bar.setBackgroundColor(GREEN);bar.addView(text(title,25,Color.WHITE,true));bar.addView(text(subtitle,13,Color.rgb(220,245,239),false));root.addView(bar);ScrollView scroll=new ScrollView(this);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(16),dp(14),dp(16),dp(30));scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root); if(Build.VERSION.SDK_INT>=35){root.setOnApplyWindowInsetsListener((v,insets)->{Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());Insets ime=insets.getInsets(WindowInsets.Type.ime());v.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom));return insets;});root.requestApplyInsets();}}
    private LinearLayout card(){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(16),dp(13),dp(16),dp(13));c.setBackgroundColor(Color.WHITE);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,dp(12));c.setLayoutParams(p);return c;}
    private EditText input(String hint,int type){EditText e=new EditText(this);e.setHint(hint);e.setTextSize(16);e.setInputType(type);e.setSingleLine(true);e.setPadding(dp(12),0,dp(12),0);e.setBackgroundColor(Color.WHITE);e.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(54)));return e;}
    private TextView label(String value){TextView v=text(value,14,DARK,true);v.setPadding(dp(2),dp(10),dp(2),dp(4));return v;}
    private void showLoading(String message){page("SplitCircle",message);ProgressBar p=new ProgressBar(this);content.addView(p,new LinearLayout.LayoutParams(-1,dp(60)));TextView t=text("Please wait…",15,MUTED,false);t.setGravity(Gravity.CENTER);content.addView(t);}

    private void showAuth(){page("SplitCircle","Sign in to share expenses with friends");final EditText name=input("Your name",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);final EditText email=input("Email address",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);final EditText password=input("Password (minimum 6 characters)",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);content.addView(label("Name"));content.addView(name);content.addView(label("Email"));content.addView(email);content.addView(label("Password"));content.addView(password);Button signIn=button("Sign in");Button register=plainButton("Create new account");content.addView(signIn,new LinearLayout.LayoutParams(-1,dp(54)));content.addView(register,new LinearLayout.LayoutParams(-1,dp(50)));addPrivacyControls();content.addView(text("Your expenses are stored in the shared SplitCircle database and protected by your account.",12,MUTED,false));signIn.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){authenticate(false,name,email,password);}});register.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){authenticate(true,name,email,password);}});}

    private void authenticate(final boolean register,EditText nameBox,EditText emailBox,EditText passwordBox){final String name=nameBox.getText().toString().trim();final String email=emailBox.getText().toString().trim();final String password=passwordBox.getText().toString();if((register&&name.length()<2)||email.length()<5||password.length()<6){toast("Enter your name, email and a password of at least 6 characters");return;}showLoading(register?"Creating your account":"Signing you in");new AsyncTask<Void,Void,String>(){Exception problem;protected String doInBackground(Void...none){try{JSONObject body=new JSONObject();body.put("email",email);body.put("password",password);body.put("returnSecureToken",true);String action=register?"signUp":"signInWithPassword";JSONObject auth=new JSONObject(http("POST",AUTH_BASE+action+"?key="+API_KEY,body.toString(),"application/json",null));idToken=auth.getString("idToken");refreshToken=auth.getString("refreshToken");userId=auth.getString("localId");if(!register){try{JSONObject profile=new JSONObject(http("GET",DB+"/users/"+userId,null,null,idToken));userName=readString(profile.getJSONObject("fields"),"name");}catch(Exception missing){if(!String.valueOf(missing.getMessage()).contains("NOT_FOUND")||name.length()<2)throw missing;userName=name;}}else{userName=name;}JSONObject userFields=new JSONObject();userFields.put("name",fString(userName));userFields.put("email",fString(auth.optString("email",email)));http("PATCH",DB+"/users/"+userId,wrapFields(userFields).toString(),"application/json",idToken);prefs().edit().putString("email",email).apply();return"ok";}catch(Exception e){problem=e;return null;}}protected void onPostExecute(String result){if(problem!=null){clearSession();showAuth();toast(friendlyError(problem));return;}saveSession();if(groupId.length()>0)loadGroup();else showGroupSetup();}}.execute();}

    private void refreshSession(){showLoading("Restoring your session");new AsyncTask<Void,Void,Boolean>(){protected Boolean doInBackground(Void...none){try{String form="grant_type=refresh_token&refresh_token="+URLEncoder.encode(refreshToken,"UTF-8");JSONObject data=new JSONObject(http("POST",TOKEN_URL,form,"application/x-www-form-urlencoded",null));idToken=data.getString("id_token");refreshToken=data.getString("refresh_token");userId=data.getString("user_id");return true;}catch(Exception e){return false;}}protected void onPostExecute(Boolean ok){if(!ok){clearSession();showAuth();toast("Please sign in again");return;}saveSession();if(groupId.length()>0)loadGroup();else showGroupSetup();}}.execute();}

    private void showGroupSetup(){page("Your expense group","Create a group or join friends using their code");LinearLayout createCard=card();createCard.addView(text("Create a new group",18,DARK,true));final EditText nameBox=input("Example: Goa Trip",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);createCard.addView(nameBox);Button create=button("Create group");createCard.addView(create,new LinearLayout.LayoutParams(-1,dp(52)));content.addView(createCard);LinearLayout joinCard=card();joinCard.addView(text("Join an existing group",18,DARK,true));final EditText codeBox=input("8-character group code",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);joinCard.addView(codeBox);Button join=button("Join group");joinCard.addView(join,new LinearLayout.LayoutParams(-1,dp(52)));content.addView(joinCard);Button shareApp=plainButton("Share SplitCircle app");Button logout=plainButton("Sign out");content.addView(shareApp,new LinearLayout.LayoutParams(-1,dp(48)));content.addView(logout,new LinearLayout.LayoutParams(-1,dp(48)));addPrivacyControls();create.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){createGroup(nameBox.getText().toString().trim());}});join.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){joinGroup(codeBox.getText().toString().trim().toUpperCase(Locale.US));}});shareApp.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){shareApp();}});logout.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){clearSession();showAuth();}});}

    private void createGroup(final String name){if(name.length()<2){toast("Enter a group name");return;}showLoading("Creating your group");new AsyncTask<Void,Void,Boolean>(){Exception problem;String newCode;protected Boolean doInBackground(Void...none){try{newCode=randomCode(8);JSONObject fields=new JSONObject();fields.put("name",fString(name));fields.put("ownerId",fString(userId));JSONArray ids=new JSONArray();ids.put(userId);fields.put("memberIds",fArray(ids));fields.put("createdAt",fInteger(System.currentTimeMillis()));http("PATCH",DB+"/groups/"+newCode+"?currentDocument.exists=false",wrapFields(fields).toString(),"application/json",idToken);writeMember(newCode);return true;}catch(Exception e){problem=e;return false;}}protected void onPostExecute(Boolean ok){if(!ok){showGroupSetup();toast(friendlyError(problem));return;}groupId=newCode;groupName=name;saveSession();loadGroup();}}.execute();}

    private void joinGroup(final String code){if(!code.matches("[A-Z0-9]{8}")){toast("Enter the 8-character group code");return;}showLoading("Joining your friends");new AsyncTask<Void,Void,Boolean>(){Exception problem;String foundName;protected Boolean doInBackground(Void...none){try{JSONObject group=new JSONObject(http("GET",DB+"/groups/"+code,null,null,idToken));JSONObject fields=group.getJSONObject("fields");foundName=readString(fields,"name");JSONArray current=readStringArray(fields,"memberIds");boolean present=false;for(int i=0;i<current.length();i++)if(userId.equals(current.getString(i)))present=true;if(!present){current.put(userId);JSONObject update=new JSONObject();update.put("memberIds",fArray(current));http("PATCH",DB+"/groups/"+code+"?updateMask.fieldPaths=memberIds&currentDocument.updateTime="+URLEncoder.encode(group.getString("updateTime"),"UTF-8"),wrapFields(update).toString(),"application/json",idToken);}writeMember(code);return true;}catch(Exception e){problem=e;return false;}}protected void onPostExecute(Boolean ok){if(!ok){showGroupSetup();toast("Unable to join. Check the group code and internet connection.");return;}groupId=code;groupName=foundName;saveSession();loadGroup();}}.execute();}

    private void writeMember(String code)throws Exception{JSONObject fields=new JSONObject();fields.put("name",fString(userName));fields.put("joinedAt",fInteger(System.currentTimeMillis()));http("PATCH",DB+"/groups/"+code+"/members/"+userId,wrapFields(fields).toString(),"application/json",idToken);}

    private void loadGroup(){showLoading("Synchronizing shared expenses");new AsyncTask<Void,Void,Boolean>(){Exception problem;protected Boolean doInBackground(Void...none){try{JSONObject group=new JSONObject(http("GET",DB+"/groups/"+groupId,null,null,idToken));groupName=readString(group.getJSONObject("fields"),"name");List<Member>newMembers=parseMembers(loadAllDocuments(DB+"/groups/"+groupId+"/members"));List<Expense>newExpenses=parseExpenses(loadAllDocuments(DB+"/groups/"+groupId+"/expenses"));members.clear();members.addAll(newMembers);expenses.clear();expenses.addAll(newExpenses);return true;}catch(Exception e){problem=e;return false;}}protected void onPostExecute(Boolean ok){if(!ok){showGroupSetup();toast(friendlyError(problem));return;}saveSession();showHome();}}.execute();}

    private void showHome(){page(groupName,"Shared group • Code "+groupId);long total=0;for(Expense e:expenses)total+=e.amountPaise;LinearLayout summary=card();summary.addView(text("GROUP TOTAL",12,MUTED,true));summary.addView(text(formatPaise(total),31,DARK,true));summary.addView(text(expenses.size()+" expenses  •  "+members.size()+" friends",14,MUTED,false));content.addView(summary);LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);Button add=button("＋ Add expense");Button balances=button("Balances");LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,dp(52),1);left.setMargins(0,0,dp(6),dp(10));actions.addView(add,left);LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,dp(52),1);right.setMargins(dp(6),0,0,dp(10));actions.addView(balances,right);content.addView(actions);LinearLayout tools=new LinearLayout(this);tools.setOrientation(LinearLayout.HORIZONTAL);Button sync=plainButton("↻ Refresh");Button share=plainButton("Share code");tools.addView(sync,new LinearLayout.LayoutParams(0,dp(48),1));tools.addView(share,new LinearLayout.LayoutParams(0,dp(48),1));content.addView(tools);LinearLayout inviteTools=new LinearLayout(this);inviteTools.setOrientation(LinearLayout.HORIZONTAL);Button shareApp=plainButton("Share app");Button invite=plainButton("Invite contact");inviteTools.addView(shareApp,new LinearLayout.LayoutParams(0,dp(48),1));inviteTools.addView(invite,new LinearLayout.LayoutParams(0,dp(48),1));content.addView(inviteTools);add.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){showAddExpense();}});balances.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){showBalances();}});sync.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){loadGroup();}});share.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){shareCode();}});shareApp.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){shareApp();}});invite.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){inviteFromContacts();}});content.addView(text("Recent expenses",18,DARK,true));if(expenses.isEmpty()){LinearLayout c=card();c.addView(text("No expenses yet. Add the first shared expense.",15,MUTED,false));content.addView(c);}for(final Expense e:expenses){LinearLayout c=card();LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);LinearLayout info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);info.addView(text(e.title,17,DARK,true));info.addView(text("Paid by "+e.payerName+"  •  "+e.date,12,MUTED,false));row.addView(info,new LinearLayout.LayoutParams(0,-2,1));row.addView(text(formatPaise(e.amountPaise),17,GREEN,true));c.addView(row);c.setOnLongClickListener(new View.OnLongClickListener(){@Override public boolean onLongClick(View v){confirmDelete(e);return true;}});content.addView(c);}Button switchGroup=plainButton("Switch group or sign out");content.addView(switchGroup,new LinearLayout.LayoutParams(-1,dp(50)));switchGroup.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){showAccountMenu();}});addPrivacyControls();content.addView(text("Long-press an expense to delete it. Tap Refresh to retrieve changes made by friends.",12,MUTED,false));}

    private void shareCode(){ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);clipboard.setPrimaryClip(ClipData.newPlainText("SplitCircle group code",groupId));Intent share=new Intent(Intent.ACTION_SEND);share.setType("text/plain");share.putExtra(Intent.EXTRA_TEXT,"Join my SplitCircle group \""+groupName+"\". Group code: "+groupId);startActivity(Intent.createChooser(share,"Share group code"));}
    private void shareApp(){Intent share=new Intent(Intent.ACTION_SEND);share.setType("text/plain");share.putExtra(Intent.EXTRA_SUBJECT,"Install SplitCircle");share.putExtra(Intent.EXTRA_TEXT,"Install SplitCircle to split expenses with friends: "+APP_DOWNLOAD_URL);startActivity(Intent.createChooser(share,"Share SplitCircle"));}
    private void inviteFromContacts(){Intent pick=new Intent(Intent.ACTION_PICK,ContactsContract.CommonDataKinds.Phone.CONTENT_URI);try{startActivityForResult(pick,PICK_CONTACT);}catch(Exception e){toast("No contacts app is available");}}
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){super.onActivityResult(requestCode,resultCode,data);if(requestCode!=PICK_CONTACT||resultCode!=RESULT_OK||data==null||data.getData()==null)return;Cursor cursor=null;try{cursor=getContentResolver().query(data.getData(),new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,ContactsContract.CommonDataKinds.Phone.NUMBER},null,null,null);if(cursor!=null&&cursor.moveToFirst()){String name=cursor.getString(0),number=cursor.getString(1);sendContactInvitation(name,number);}else toast("Unable to read that contact");}catch(Exception e){toast("Unable to open that contact");}finally{if(cursor!=null)cursor.close();}}
    private void sendContactInvitation(String name,String number){String message="Hi "+name+", join my SplitCircle group \""+groupName+"\". Install the app: "+APP_DOWNLOAD_URL+" Then create an account and enter group code: "+groupId;Intent sms=new Intent(Intent.ACTION_SENDTO);sms.setData(Uri.parse("smsto:"+Uri.encode(number)));sms.putExtra("sms_body",message);try{startActivity(sms);}catch(Exception e){Intent share=new Intent(Intent.ACTION_SEND);share.setType("text/plain");share.putExtra(Intent.EXTRA_TEXT,message);startActivity(Intent.createChooser(share,"Send invitation to "+name));}}
    private void showAccountMenu(){new AlertDialog.Builder(this).setTitle("Account and group").setItems(new String[]{"Join or create another group","Sign out","Cancel"},new DialogInterface.OnClickListener(){@Override public void onClick(DialogInterface d,int which){if(which==0){groupId=groupName="";saveSession();showGroupSetup();}else if(which==1){clearSession();showAuth();}}}).show();}

    private void showAddExpense(){if(members.isEmpty()){toast("Refresh the group first");return;}page("Add expense","Choose exactly who shared this expense");final EditText title=input("What was it for?",InputType.TYPE_CLASS_TEXT);final EditText amount=input("Amount (₹)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);content.addView(label("Description"));content.addView(title);content.addView(label("Amount"));content.addView(amount);final Spinner payer=new Spinner(this);List<String>names=new ArrayList<String>();for(Member m:members)names.add(m.name);payer.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,names));content.addView(label("Paid by"));content.addView(payer,new LinearLayout.LayoutParams(-1,dp(54)));content.addView(label("Split equally between"));LinearLayout checks=card();final List<CheckBox>boxes=new ArrayList<CheckBox>();for(Member m:members){CheckBox cb=new CheckBox(this);cb.setText(m.name);cb.setTextSize(16);cb.setChecked(true);cb.setPadding(0,dp(4),0,dp(4));boxes.add(cb);checks.addView(cb);}content.addView(checks);Button save=button("Save shared expense");Button cancel=plainButton("Cancel");content.addView(save,new LinearLayout.LayoutParams(-1,dp(54)));content.addView(cancel,new LinearLayout.LayoutParams(-1,dp(48)));cancel.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){showHome();}});save.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){String t=title.getText().toString().trim(),a=amount.getText().toString().trim();long paise;try{paise=Math.round(Double.parseDouble(a)*100);}catch(Exception ex){toast("Enter a valid amount");return;}final List<Member>selected=new ArrayList<Member>();for(int i=0;i<boxes.size();i++)if(boxes.get(i).isChecked())selected.add(members.get(i));if(t.length()==0||paise<=0||selected.isEmpty()){toast("Enter description, positive amount and participants");return;}uploadExpense(t,paise,members.get(payer.getSelectedItemPosition()),selected);}});}

    private void uploadExpense(final String title,final long paise,final Member payer,final List<Member>selected){showLoading("Saving for everyone");new AsyncTask<Void,Void,Boolean>(){Exception problem;protected Boolean doInBackground(Void...none){try{JSONObject fields=new JSONObject();fields.put("title",fString(title));fields.put("amountPaise",fInteger(paise));fields.put("payerId",fString(payer.id));fields.put("payerName",fString(payer.name));JSONArray ids=new JSONArray(),names=new JSONArray();for(Member m:selected){ids.put(m.id);names.put(m.name);}fields.put("participantIds",fArray(ids));fields.put("participantNames",fArray(names));fields.put("date",fString(new SimpleDateFormat("dd MMM yyyy",Locale.getDefault()).format(new Date())));fields.put("createdAt",fInteger(System.currentTimeMillis()));fields.put("createdBy",fString(userId));http("PATCH",DB+"/groups/"+groupId+"/expenses/"+randomCode(18)+"?currentDocument.exists=false",wrapFields(fields).toString(),"application/json",idToken);return true;}catch(Exception e){problem=e;return false;}}protected void onPostExecute(Boolean ok){if(!ok){showHome();toast(friendlyError(problem));}else loadGroup();}}.execute();}
    private void confirmDelete(final Expense e){new AlertDialog.Builder(this).setTitle("Delete expense?").setMessage(e.title+" will be removed for every group member.").setNegativeButton("Cancel",null).setPositiveButton("Delete",new DialogInterface.OnClickListener(){@Override public void onClick(DialogInterface d,int w){deleteExpense(e);}}).show();}
    private void deleteExpense(final Expense e){showLoading("Deleting shared expense");api("DELETE",DB+"/groups/"+groupId+"/expenses/"+e.id,null,idToken,new ResultCallback(){@Override public void done(String result,Exception error){if(error!=null){showHome();toast(friendlyError(error));}else loadGroup();}});}

    private void showBalances(){page("Balances","Positive gets back; negative owes");final Map<String,Double>bal=balances();for(Member m:members){double v=bal.containsKey(m.id)?bal.get(m.id):0;LinearLayout c=card();LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.addView(text(m.name,17,DARK,true),new LinearLayout.LayoutParams(0,-2,1));row.addView(text((v>=0?"+":"")+formatPaise(v),17,v>=-0.5?GREEN:Color.rgb(190,67,54),true));c.addView(row);content.addView(c);}content.addView(text("Suggested settlements",19,DARK,true));List<String>settlements=settlements(bal);if(settlements.isEmpty()){LinearLayout c=card();c.addView(text("Everyone is settled up ✓",16,GREEN,true));content.addView(c);}else for(String s:settlements){LinearLayout c=card();c.addView(text(s,16,DARK,true));content.addView(c);}Button back=button("Back to expenses");back.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){showHome();}});content.addView(back,new LinearLayout.LayoutParams(-1,dp(52)));}
    private Map<String,Double>balances(){Map<String,Double>b=new LinkedHashMap<String,Double>();for(Member m:members)b.put(m.id,0d);for(Expense e:expenses){if(b.containsKey(e.payerId))b.put(e.payerId,b.get(e.payerId)+e.amountPaise);if(e.participantIds.isEmpty())continue;long share=e.amountPaise/e.participantIds.size(), remainder=e.amountPaise%e.participantIds.size();for(int k=0;k<e.participantIds.size();k++){String id=e.participantIds.get(k);if(b.containsKey(id))b.put(id,b.get(id)-share-(k<remainder?1:0));}}return b;}
    private List<String>settlements(Map<String,Double>bal){class P{String n;double v;P(String n,double v){this.n=n;this.v=v;}}List<P>owe=new ArrayList<P>(),get=new ArrayList<P>();for(Member m:members){double v=bal.get(m.id);if(v<-0.5)owe.add(new P(m.name,-v));else if(v>0.5)get.add(new P(m.name,v));}List<String>out=new ArrayList<String>();int i=0,j=0;while(i<owe.size()&&j<get.size()){P o=owe.get(i),g=get.get(j);double v=Math.min(o.v,g.v);out.add(o.n+" pays "+g.n+"  "+formatPaise(v));o.v-=v;g.v-=v;if(o.v<0.5)i++;if(g.v<0.5)j++;}return out;}

    private List<Member>parseMembers(JSONObject root)throws Exception{List<Member>out=new ArrayList<Member>();JSONArray docs=root.optJSONArray("documents");if(docs==null)return out;for(int i=0;i<docs.length();i++){JSONObject d=docs.getJSONObject(i),f=d.getJSONObject("fields");Member m=new Member();m.id=lastPath(d.getString("name"));m.name=readString(f,"name");m.email=readString(f,"email");out.add(m);}Collections.sort(out,new Comparator<Member>(){public int compare(Member a,Member b){return a.name.compareToIgnoreCase(b.name);}});return out;}
    private List<Expense>parseExpenses(JSONObject root)throws Exception{List<Expense>out=new ArrayList<Expense>();JSONArray docs=root.optJSONArray("documents");if(docs==null)return out;for(int i=0;i<docs.length();i++){JSONObject d=docs.getJSONObject(i),f=d.getJSONObject("fields");Expense e=new Expense();e.id=lastPath(d.getString("name"));e.title=readString(f,"title");e.payerId=readString(f,"payerId");e.payerName=readString(f,"payerName");e.date=readString(f,"date");e.amountPaise=readLong(f,"amountPaise");e.createdAt=readLong(f,"createdAt");e.participantIds=jsonToList(readStringArray(f,"participantIds"));e.participantNames=jsonToList(readStringArray(f,"participantNames"));out.add(e);}Collections.sort(out,new Comparator<Expense>(){public int compare(Expense a,Expense b){return a.createdAt==b.createdAt?0:(a.createdAt>b.createdAt?-1:1);}});return out;}

    private void api(final String method,final String url,final String body,final String token,final ResultCallback callback){new AsyncTask<Void,Void,String>(){Exception problem;protected String doInBackground(Void...none){try{return http(method,url,body,"application/json",token);}catch(Exception e){problem=e;return null;}}protected void onPostExecute(String result){callback.done(result,problem);}}.execute();}
    private String http(String method,String address,String body,String contentType,String token)throws Exception{if(address.startsWith(DB)&&token!=null&&token.length()>0){token=freshToken();}HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();c.setRequestMethod(method);c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setRequestProperty("Accept","application/json");if(token!=null&&token.length()>0)c.setRequestProperty("Authorization","Bearer "+token);if(body!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type",contentType+"; charset=UTF-8");OutputStream os=c.getOutputStream();os.write(body.getBytes("UTF-8"));os.close();}int code=c.getResponseCode();InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();String response=readAll(in);c.disconnect();if(code<200||code>=300)throw new Exception(response.length()>0?response:"HTTP "+code);return response;}
    private void addPrivacyControls(){
        Button privacy=plainButton("Privacy policy"), deletion=plainButton("Request account deletion");
        content.addView(privacy,new LinearLayout.LayoutParams(-1,dp(48)));
        content.addView(deletion,new LinearLayout.LayoutParams(-1,dp(48)));
        privacy.setOnClickListener(v->openPolicy(BuildConfig.PRIVACY_URL));
        deletion.setOnClickListener(v->openPolicy(BuildConfig.DELETION_URL));
    }
    private void openPolicy(String url){
        if(!url.startsWith("https://")){toast("This test build has no configured policy website.");return;}
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast("No browser is available");}
    }
    private JSONObject loadAllDocuments(String address)throws Exception{
        JSONArray all=new JSONArray();String next="";
        do{String query=address+"?pageSize=100"+(next.isEmpty()?"":"&pageToken="+URLEncoder.encode(next,"UTF-8"));
            JSONObject page=new JSONObject(http("GET",query,null,null,idToken));
            JSONArray docs=page.optJSONArray("documents");if(docs!=null)for(int i=0;i<docs.length();i++)all.put(docs.getJSONObject(i));
            next=page.optString("nextPageToken","");
        }while(!next.isEmpty());
        JSONObject result=new JSONObject();result.put("documents",all);return result;
    }
    private synchronized String freshToken() throws Exception {
        try{String[] parts=idToken.split("\\.");String payload=new String(android.util.Base64.decode(parts[1],android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING),"UTF-8");
            if(new JSONObject(payload).getLong("exp")*1000L>System.currentTimeMillis()+300000L)return idToken;
        }catch(Exception ignored){}
        String form="grant_type=refresh_token&refresh_token="+URLEncoder.encode(refreshToken,"UTF-8");
        JSONObject data=new JSONObject(http("POST",TOKEN_URL,form,"application/x-www-form-urlencoded",null));
        idToken=data.getString("id_token");refreshToken=data.getString("refresh_token");saveSession();return idToken;
    }
    private String readAll(InputStream in)throws Exception{if(in==null)return"";BufferedReader r=new BufferedReader(new InputStreamReader(in,"UTF-8"));StringBuilder b=new StringBuilder();String line;while((line=r.readLine())!=null)b.append(line);r.close();return b.toString();}
    private JSONObject wrapFields(JSONObject fields)throws Exception{JSONObject d=new JSONObject();d.put("fields",fields);return d;}
    private JSONObject fString(String v)throws Exception{JSONObject x=new JSONObject();x.put("stringValue",v);return x;}
    private JSONObject fInteger(long v)throws Exception{JSONObject x=new JSONObject();x.put("integerValue",String.valueOf(v));return x;}
    private JSONObject fArray(JSONArray strings)throws Exception{JSONArray values=new JSONArray();for(int i=0;i<strings.length();i++)values.put(fString(strings.getString(i)));JSONObject a=new JSONObject();a.put("values",values);JSONObject x=new JSONObject();x.put("arrayValue",a);return x;}
    private String readString(JSONObject fields,String key){JSONObject x=fields.optJSONObject(key);return x==null?"":x.optString("stringValue","");}
    private long readLong(JSONObject fields,String key){try{return Long.parseLong(fields.getJSONObject(key).optString("integerValue","0"));}catch(Exception e){return 0;}}
    private JSONArray readStringArray(JSONObject fields,String key)throws Exception{JSONArray out=new JSONArray();JSONObject x=fields.optJSONObject(key);if(x==null)return out;JSONObject av=x.optJSONObject("arrayValue");if(av==null)return out;JSONArray values=av.optJSONArray("values");if(values==null)return out;for(int i=0;i<values.length();i++)out.put(values.getJSONObject(i).optString("stringValue",""));return out;}
    private List<String>jsonToList(JSONArray a)throws Exception{List<String>out=new ArrayList<String>();for(int i=0;i<a.length();i++)out.add(a.getString(i));return out;}
    private String lastPath(String path){return path.substring(path.lastIndexOf('/')+1);}
    private String randomCode(int length){String chars="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";SecureRandom r=new SecureRandom();StringBuilder b=new StringBuilder();for(int i=0;i<length;i++)b.append(chars.charAt(r.nextInt(chars.length())));return b.toString();}
    private String formatPaise(long p){return money.format(p/100.0);} private String formatPaise(double p){return money.format(p/100.0);}
    private String friendlyError(Exception e){String m=e==null?"Unknown error":e.getMessage();if(m==null)m="Unknown error";if(m.contains("EMAIL_EXISTS"))return"This email already has an account";if(m.contains("INVALID_LOGIN_CREDENTIALS")||m.contains("INVALID_PASSWORD"))return"Incorrect email or password";if(m.contains("EMAIL_NOT_FOUND"))return"No account exists for this email";if(m.contains("WEAK_PASSWORD"))return"Password must have at least 6 characters";if(m.contains("PERMISSION_DENIED"))return"Your account does not have access to this group";if(m.contains("NOT_FOUND"))return"Group not found";return"Network or server error. Please try again.";}
    private int dp(int n){return(int)(n*getResources().getDisplayMetrics().density+.5f);} private void toast(String v){Toast.makeText(this,v,Toast.LENGTH_LONG).show();}
    @Override public void onBackPressed(){if(groupId.length()>0)showHome();else if(userId.length()>0)showGroupSetup();else super.onBackPressed();}
}

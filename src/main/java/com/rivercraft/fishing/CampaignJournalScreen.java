package com.rivercraft.fishing;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

final class CampaignJournalScreen extends Screen {
    private enum Tab { ALL, ACTIVE, COMPLETE, HISTORY }
    private record Row(int icon,Component name,int number,int accent,int chapter){}
    private record Line(FormattedCharSequence text,int color){}
    private record Layout(int x,int y,int w,int h,int spine,int top,int bottom){}
    private static final int GOLD=0xffe6bc76, CREAM=0xffeee0bc, TEAL=0xff8fd8ca, MUTED=0xffb4bcb3;
    private static final int INK=0xff261812, SEPIA=0xff493021, GREEN_INK=0xff214644;
    private static final ResourceLocation OAK=texture("oak"), PAPER=texture("paper"), LEATHER=texture("leather"),
        COMPASS=texture("compass"), CHART=texture("chart"), BRONZE=texture("bronze"), ICONS=texture("icons");
    private static final int CHAPTER=0, QUEST=1, ACTIVE=2, DONE=3, LOCK=4, DIALOGUE=5, LETTER=6, PLACE=7, REWARD=8, PORTRAIT=9;
    private static final int ENTRY_QUEST=0;
    private static final int ENTRY_DIALOG=ENTRY_QUEST+CampaignQuest.ORDER.size();
    private static final int ENTRY_LETTER=ENTRY_DIALOG+CampaignJournal.DIALOGS.size();
    private static final int ENTRY_PLACE=ENTRY_LETTER+7;
    private static final int ENTRY_PORTRAITS=ENTRY_PLACE+CampaignQuest.CITIES.size();

    private CampaignJournal.Snapshot state;
    private Tab tab=Tab.ALL;
    private int selected,history=-1,listScroll,detailScroll;
    private int detailHeight;
    private int questButtonY=-1;
    private boolean slideList,slideDetail;
    private float scale=1;

    CampaignJournalScreen(CampaignJournal.Snapshot state){
        super(CampaignJournal.text("title"));
        this.state=state;
        selected=state.active()>=0?state.active():Math.max(0,state.completed()-1);
    }

    void update(CampaignJournal.Snapshot next){
        if(!java.util.Objects.equals(state.team(),next.team())){
            selected=Math.max(0,next.active());history=-1;listScroll=0;detailScroll=0;
        }else if(tab==Tab.ACTIVE || state.active()!=next.active() && selected==state.active()){
            selected=next.active()<0?Math.max(0,next.completed()-1):next.active();
            detailScroll=0;
        }
        state=next;
    }

    @Override public boolean isPauseScreen(){return false;}

    private Layout layout(){
        scale=Math.min(1,Math.min(width/350f,height/220f));
        int displayW=(int)(width/scale),displayH=(int)(height/scale);
        int w=Math.min(590,displayW-16),h=Math.min(388,displayH-12);
        int x=(displayW-w)/2,y=(displayH-h)/2;
        return new Layout(x,y,w,h,x+w*39/100,y+61,y+h-14);
    }

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial){
        var box=layout();
        int mx=(int)(mouseX/scale),my=(int)(mouseY/scale);
        renderBackground(g);
        g.pose().pushPose();
        g.pose().scale(scale,scale,1);
        frame(g,box);
        if(state.started()){
            tabs(g,box,mx,my);
            left(g,box,mx,my);
            right(g,box,mx,my);
        }else intro(g,box);
        if(hover(mx,my,box.x+box.w-28,box.y+9,17,16))
            g.renderTooltip(font,CampaignJournal.text("close"),mx,my);
        g.pose().popPose();
    }

    private void frame(GuiGraphics g,Layout b){
        image(g,OAK,b.x,b.y,b.w,b.h,256,256);
        g.renderOutline(b.x,b.y,b.w,b.h,0xffa67d45);
        g.renderOutline(b.x+2,b.y+2,b.w-4,b.h-4,0xff3c2c21);
        image(g,COMPASS,b.x+9,b.y+6,29,29,128,128);
        g.drawString(font,title,b.x+45,b.y+9,GOLD,true);
        var subtitle=state.started()?CampaignJournal.text("progress",state.completed(),CampaignQuest.ORDER.size())
            :CampaignJournal.text("subtitle");
        g.drawString(font,font.plainSubstrByWidth(subtitle.getString(),b.w-86),b.x+45,b.y+22,MUTED,false);
        image(g,BRONZE,b.x+9,b.y+36,b.w-18,2,128,32);
        g.drawCenteredString(font,"×",b.x+b.w-20,b.y+13,CREAM);
    }

    private void intro(GuiGraphics g,Layout b){
        int top=b.y+46,w=b.w-26,h=b.h-58,x=b.x+13;
        image(g,LEATHER,x,top,w,h,256,256);
        int chart=Math.min(h-24,w/3);
        image(g,CHART,x+10,top+(h-chart)/2,chart,chart,256,256);
        int textX=x+22+chart;
        var intro=new ArrayList<Line>();
        paragraph(intro,CampaignJournal.text("intro.title"),w-chart-40,GOLD);
        intro.add(new Line(FormattedCharSequence.EMPTY,GOLD));
        paragraph(intro,CampaignJournal.text("intro.text",CampaignClient.JOURNAL.getTranslatedKeyMessage()),w-chart-40,CREAM);
        int y=top+(h-intro.size()*11)/2;
        for(var line:intro){g.drawString(font,line.text,textX,y,line.color,false);y+=11;}
    }

    private int tabWidth(Layout b){return (b.w-26)/Tab.values().length;}
    private void tabs(GuiGraphics g,Layout b,int mx,int my){
        int tw=tabWidth(b),x=b.x+13,y=b.y+42;
        for(Tab value:Tab.values()){
            boolean current=tab==value;
            boolean hovered=hover(mx,my,x,y,tw-2,15);
            g.fill(x,y,x+tw-2,y+15,current?0xff315354:hovered?0xff253738:0xff131e21);
            if(current||hovered)g.fill(x,y+14,x+tw-2,y+15,current?TEAL:GOLD);
            g.drawCenteredString(font,CampaignJournal.text("tab."+value.name().toLowerCase(Locale.ROOT)),x+(tw-2)/2,y+4,current?TEAL:CREAM);
            x+=tw;
        }
    }

    private List<Row> rows(){
        var rows=new ArrayList<Row>();
        if(tab==Tab.HISTORY){
            if(state.completed()>0)rows.add(new Row(CHAPTER,CampaignJournal.text("history.completed"),-1,GOLD,-1));
            for(int i=state.completed()-1;i>=0;i--)rows.add(new Row(DONE,CampaignJournal.quest(i,"title"),ENTRY_QUEST+i,TEAL,-1));
            if(!state.dialogs().isEmpty())rows.add(new Row(DIALOGUE,CampaignJournal.text("history.dialogs"),-1,GOLD,-1));
            for(int i:state.dialogs())rows.add(new Row(DIALOGUE,CampaignJournal.text("history.dialog."+CampaignJournal.DIALOGS.get(i)),ENTRY_DIALOG+i,GOLD,-1));
            if(state.letters()!=0)rows.add(new Row(LETTER,CampaignJournal.text("history.letters"),-1,GOLD,-1));
            for(int i=0;i<7;i++)if((state.letters()&(1<<i))!=0)rows.add(new Row(LETTER,CampaignJournal.letter(i,"title"),ENTRY_LETTER+i,GOLD,-1));
            if(!state.places().isEmpty())rows.add(new Row(PLACE,CampaignJournal.text("history.places"),-1,GOLD,-1));
            for(var place:state.places())rows.add(new Row(PLACE,CampaignJournal.city(place.city()),ENTRY_PLACE+place.city(),TEAL,-1));
            if(state.portraits()!=0)rows.add(new Row(PORTRAIT,CampaignJournal.text("history.portraits"),ENTRY_PORTRAITS,CREAM,-1));
            return rows;
        }
        for(int chapter=0;chapter<CampaignQuest.CHAPTERS.size();chapter++){
            int start=chapter*3;
            if(tab==Tab.ACTIVE && (state.active()<start||state.active()>=start+3) || tab==Tab.COMPLETE && start>=state.completed())continue;
            boolean open=state.known(start);
            var heading=CampaignJournal.text(open?"chapter."+chapter:"chapter.locked",chapter+1);
            rows.add(new Row(open?CHAPTER:LOCK,heading,-1,open?GOLD:MUTED,chapter));
            for(int i=start;i<start+3;i++){
                boolean active=state.active(i),done=i<state.completed(),known=state.known(i);
                if(tab==Tab.ACTIVE && !active || tab==Tab.COMPLETE && !done)continue;
                rows.add(new Row(active?ACTIVE:done?DONE:known?QUEST:LOCK,
                    known?CampaignJournal.quest(i,"title"):CampaignJournal.text("quest.locked",i%3+1),i,
                    active||done?TEAL:known?CREAM:MUTED,-1));
            }
        }
        return rows;
    }

    private int listHeight(Layout b){return b.bottom-b.top-7;}
    private int listRange(Layout b,List<Row> rows){return Math.max(0,rows.size()*20-listHeight(b));}
    private void left(GuiGraphics g,Layout b,int mx,int my){
        int x=b.x+10,w=b.spine-x-4;
        image(g,LEATHER,x,b.top,w,b.bottom-b.top+2,256,256);
        var rows=rows();
        if(tab==Tab.HISTORY && rows.stream().noneMatch(row->row.number>=0 && row.number==history))
            history=rows.stream().filter(row->row.number>=0).findFirst().map(Row::number).orElse(-1);
        listScroll=clamp(listScroll,listRange(b,rows));
        clip(g,x+1,b.top+4,x+w-1,b.bottom-3);
        int y=b.top+4-listScroll;
        for(var row:rows){
            if(y>b.bottom)break;
            if(y+20>=b.top){
                boolean selectedRow=row.number>=0 && (tab==Tab.HISTORY?history==row.number:selected==row.number);
                boolean hovered=row.number>=0 && my>=b.top+4 && my<b.bottom-3 && hover(mx,my,x+3,y,w-9,19);
                if(selectedRow||hovered)g.fill(x+3,y,x+w-5,y+19,selectedRow?0xff294848:0xff263337);
                if(selectedRow)g.fill(x+3,y,x+4,y+19,TEAL);
                icon(g,row.icon,x+7,y+5);
                int available=w-29;
                if(row.chapter>=0){
                    int count=clamp(state.completed()-row.chapter*3,3);
                    available-=24;
                    g.fill(x+w-26,y+5,x+w-7,y+8,0xff473f34);
                    g.fill(x+w-26,y+5,x+w-26+count*19/3,y+8,TEAL);
                    g.drawString(font,count+"/3",x+w-25,y+10,row.accent,false);
                }
                g.drawString(font,font.plainSubstrByWidth(row.name.getString(),available),x+21,y+6,row.accent,false);
            }
            y+=20;
        }
        g.disableScissor();
        scrollbar(g,x+w-5,b.top+4,listHeight(b),listScroll,listRange(b,rows),TEAL);
    }

    private void right(GuiGraphics g,Layout b,int mx,int my){
        int x=b.spine+3,w=b.x+b.w-x-10,y=b.top,h=b.bottom-y+2;
        image(g,PAPER,x,y,w,h,256,256);
        g.fill(x+8,y+5,x+w-8,y+h-4,0xb8efd4a0);
        var lines=new ArrayList<Line>();
        int entry=tab==Tab.HISTORY?history:selected;
        int content=w-36;
        boolean showQuest=entry>=0 && entry<CampaignQuest.ORDER.size() && (tab!=Tab.ACTIVE || state.active()>=0)
            && (tab!=Tab.COMPLETE || entry<state.completed());
        boolean known=showQuest && state.known(entry);
        if(showQuest && !known)paragraph(lines,CampaignJournal.text("locked.detail"),content,INK);
        if(known){
            paragraph(lines,CampaignJournal.quest(entry,"title").copy().withStyle(ChatFormatting.BOLD),content,INK);
            space(lines);
            paragraph(lines,CampaignJournal.quest(entry,"description"),content,SEPIA);
            space(lines);
            paragraph(lines,CampaignJournal.text("goals").copy().withStyle(ChatFormatting.BOLD),content,GREEN_INK);
            paragraph(lines,CampaignJournal.quest(entry,"objective"),content,INK);
            if(state.active(entry) && state.total()>1)
                paragraph(lines,CampaignJournal.text("live."+CampaignQuest.ORDER.get(entry).toLowerCase(Locale.ROOT),state.current(),state.total()),content,GREEN_INK);
            var place=state.place(CampaignQuest.cityIndex(CampaignQuest.ORDER.get(entry)));
            if(place!=null){space(lines);paragraph(lines,CampaignJournal.text("destination",CampaignJournal.city(place.city()),place.x(),place.z()),content,INK);}
        }else if(!showQuest && tab==Tab.HISTORY && entry>=0){
            historyLines(lines,entry,content);
        }else if(!showQuest){
            paragraph(lines,CampaignJournal.text(tab==Tab.COMPLETE?"empty.complete":tab==Tab.HISTORY?"empty.history":"empty.active"),content,INK);
        }
        questButtonY=known && state.active(entry) && tab!=Tab.HISTORY?b.bottom-24:-1;
        int viewTop=y+11,viewBottom=questButtonY>=0?questButtonY-4:b.bottom-7;
        int foot=known?24:0;
        var reward=known?reward(entry):ItemStack.EMPTY;
        boolean rights=known && entry==28;
        int letter=known?CampaignQuest.letter(CampaignQuest.ORDER.get(entry)):-1;
        if(!reward.isEmpty()||rights || letter>=0)foot+=34;
        if(letter>=0 && !reward.isEmpty())foot+=18;
        detailHeight=Math.max(0,lines.size()*11+foot-(viewBottom-viewTop));
        detailScroll=clamp(detailScroll,detailHeight);
        clip(g,x+11,viewTop,x+w-12,viewBottom);
        int xx=x+17,yy=viewTop-detailScroll;
        for(var row:lines){g.drawString(font,row.text,xx,yy,row.color,false);yy+=11;}
        if(known){
            int total=CampaignJournal.total(entry),current=entry<state.completed()?total:state.current();
            g.drawString(font,CampaignJournal.text("count",current,total),xx,yy+1,GREEN_INK,false);
            int bar=Math.min(w-34,180);
            g.fill(xx,yy+13,xx+bar,yy+17,0xff9e7952);
            g.fill(xx,yy+13,xx+bar*current/total,yy+17,0xff34736a);
            yy+=24;
        }
        boolean rewardHover=false;
        if(!reward.isEmpty()||rights||letter>=0){
            icon(g,REWARD,xx,yy+2);
            g.drawString(font,CampaignJournal.text("rewards"),xx+14,yy+3,GREEN_INK,false);
            if(rights)g.drawString(font,font.plainSubstrByWidth(CampaignJournal.text("reward.rights").getString(),w-56),xx+14,yy+16,INK,false);
            else if(!reward.isEmpty()){
                g.renderItem(reward,xx+13,yy+12);
                g.renderItemDecorations(font,reward,xx+13,yy+12);
                g.drawString(font,font.plainSubstrByWidth(reward.getHoverName().getString(),w-70),xx+33,yy+16,INK,false);
                rewardHover=hover(mx,my,xx+13,yy+12,16,16)&&my>=viewTop&&my<viewBottom;
            }
            if(letter>=0){
                int lineY=yy+(!reward.isEmpty()?35:17);
                icon(g,LETTER,xx+14,lineY-2);
                g.drawString(font,CampaignJournal.text("reward.letter",letter+1),xx+29,lineY,INK,false);
            }
        }
        g.disableScissor();
        scrollbar(g,x+w-13,viewTop,viewBottom-viewTop,detailScroll,detailHeight,GREEN_INK);
        if(questButtonY>=0){
            boolean hovered=hover(mx,my,x+17,questButtonY,w-34,17);
            g.fill(x+17,questButtonY,x+w-17,questButtonY+17,hovered?0xff356462:0xff253d3a);
            g.renderOutline(x+17,questButtonY,w-34,17,0xffad804e);
            g.drawCenteredString(font,CampaignJournal.text(state.tracking()?"untrack":"track"),x+w/2,questButtonY+5,CREAM);
        }
        if(rewardHover)g.renderTooltip(font,reward,mx,my);
    }

    private void historyLines(List<Line> lines,int entry,int w){
        if(entry==ENTRY_PORTRAITS){
            paragraph(lines,CampaignJournal.text("history.portraits"),w,INK);
            space(lines);
            for(int i=0;i<16;i++)if((state.portraits()&(1<<i))!=0){
                paragraph(lines,RiverCraft.portraitAt(i).getDescription(),w,GREEN_INK);
                if((state.evidence()&(1<<i))!=0)
                    paragraph(lines,Component.translatable(CampaignJournal.PREFIX+String.format(Locale.ROOT,"p%02d",i+1)),w,INK);
            }
        }else if(entry>=ENTRY_PLACE){
            var place=state.place(entry-ENTRY_PLACE);
            if(place!=null){
                paragraph(lines,CampaignJournal.city(place.city()),w,INK);
                space(lines);
                paragraph(lines,CampaignJournal.text("destination",CampaignJournal.city(place.city()),place.x(),place.z()),w,SEPIA);
            }
        }else if(entry>=ENTRY_LETTER){
            int id=entry-ENTRY_LETTER;
            paragraph(lines,CampaignJournal.letter(id,"title"),w,GREEN_INK);
            space(lines);
            paragraph(lines,CampaignJournal.letter(id,"text"),w,INK);
        }else if(entry>=ENTRY_DIALOG){
            int id=entry-ENTRY_DIALOG;
            paragraph(lines,CampaignJournal.text("history.dialog."+CampaignJournal.DIALOGS.get(id)),w,GREEN_INK);
            space(lines);
            paragraph(lines,CampaignJournal.dialog(id),w,INK);
        }
    }

    private static ItemStack reward(int quest){
        return switch(CampaignQuest.ORDER.get(quest)){
            case "Q01c"->new ItemStack(Ships.KIT.get());
            case "Q02a"->new ItemStack(Items.EMERALD,2);
            case "Q03c"->new ItemStack(Ships.CUTTER.get());
            case "Q07c"->new ItemStack(Ships.WANDERER.get());
            case "Q08b"->new ItemStack(RiverCraft.ALT_STORM.get());
            default->ItemStack.EMPTY;
        };
    }

    private void select(Tab value,Layout b){
        tab=value;listScroll=0;detailScroll=0;
        if(value==Tab.ACTIVE && state.active()>=0)selected=state.active();
        if(value==Tab.COMPLETE && selected>=state.completed())selected=Math.max(0,state.completed()-1);
        if(value==Tab.HISTORY)history=-1;
        var rows=rows();
        if(value==Tab.ALL)for(int i=0;i<rows.size();i++)if(rows.get(i).number==selected){
            listScroll=clamp(i*20-24,listRange(b,rows));break;
        }
    }

    @Override protected void init(){if(tab==Tab.ALL)select(tab,layout());}

    @Override public boolean mouseClicked(double x,double y,int button){
        if(button!=0)return super.mouseClicked(x,y,button);
        var b=layout();int mx=(int)(x/scale),my=(int)(y/scale);
        if(hover(mx,my,b.x+b.w-28,b.y+9,17,16)){onClose();return true;}
        if(!state.started())return false;
        if(hover(mx,my,b.x+13,b.y+42,tabWidth(b)*4,15)){
            select(Tab.values()[(mx-b.x-13)/tabWidth(b)],b);return true;
        }
        if(hover(mx,my,b.spine-14,b.top+4,12,listHeight(b))){
            slideList=true;dragTo(b,my,true);return true;
        }
        if(hover(mx,my,b.x+b.w-25,b.top+11,11,(questButtonY>=0?questButtonY-4:b.bottom-7)-b.top-11)){
            slideDetail=true;dragTo(b,my,false);return true;
        }
        if(hover(mx,my,b.x+12,b.top+4,b.spine-b.x-19,listHeight(b))){
            var rows=rows();int row=(my-b.top-4+listScroll)/20;
            if(row<rows.size()&&rows.get(row).number>=0){
                if(tab==Tab.HISTORY)history=rows.get(row).number;
                else selected=rows.get(row).number;
                detailScroll=0;return true;
            }
        }
        if(questButtonY>=0 && state.active(selected) && hover(mx,my,b.spine+20,questButtonY,b.x+b.w-b.spine-46,17)){
            FishingNetwork.trackJournal(selected,!state.tracking());return true;
        }
        return false;
    }

    @Override public boolean mouseReleased(double x,double y,int button){slideList=false;slideDetail=false;return super.mouseReleased(x,y,button);}
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){
        if(!slideList&&!slideDetail)return super.mouseDragged(x,y,button,dx,dy);
        var b=layout();dragTo(b,(int)(y/scale),slideList);return true;
    }
    private void dragTo(Layout b,int mouseY,boolean left){
        int top=b.top+(left?4:11);
        int h=left?listHeight(b):(questButtonY>=0?questButtonY-4:b.bottom-7)-top;
        int range=left?listRange(b,rows()):detailHeight;
        int value=clamp(Math.round((mouseY-top)/(float)Math.max(1,h)*range),range);
        if(left)listScroll=value;else detailScroll=value;
    }

    @Override public boolean mouseScrolled(double x,double y,double amount){
        var b=layout();
        if(y/scale<b.top||y/scale>b.bottom)return false;
        if(x/scale<b.spine)listScroll=clamp(listScroll-(int)Math.round(amount*40),listRange(b,rows()));
        else detailScroll=clamp(detailScroll-(int)Math.round(amount*33),detailHeight);
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(CampaignClient.JOURNAL.matches(key,scan)){onClose();return true;}
        if(state.started() && key==GLFW.GLFW_KEY_TAB){select(Tab.values()[(tab.ordinal()+(hasShiftDown()?3:1))%4],layout());return true;}
        if(key==GLFW.GLFW_KEY_PAGE_DOWN||key==GLFW.GLFW_KEY_PAGE_UP){
            detailScroll=clamp(detailScroll+(key==GLFW.GLFW_KEY_PAGE_DOWN?66:-66),detailHeight);return true;
        }
        if(state.started() && (key==GLFW.GLFW_KEY_DOWN||key==GLFW.GLFW_KEY_UP)){
            var list=rows();int id=tab==Tab.HISTORY?history:selected,index=-1;
            for(int i=0;i<list.size();i++)if(list.get(i).number==id){index=i;break;}
            int direction=key==GLFW.GLFW_KEY_DOWN?1:-1;
            for(int i=index+direction;i>=0&&i<list.size();i+=direction){
                if(list.get(i).number<0)continue;
                if(tab==Tab.HISTORY)history=list.get(i).number;else selected=list.get(i).number;
                detailScroll=0;var b=layout();
                if(i*20<listScroll || i*20+20>listScroll+listHeight(b))
                    listScroll=clamp(i*20-listHeight(b)/2,listRange(b,list));
                break;
            }
            return true;
        }
        if(key==GLFW.GLFW_KEY_ENTER && tab!=Tab.HISTORY && state.active(selected)){
            FishingNetwork.trackJournal(selected,!state.tracking());return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }

    private void paragraph(List<Line> lines,Component text,int width,int color){
        for(var row:font.split(text,Math.max(24,width)))lines.add(new Line(row,color));
    }
    private static void space(List<Line> lines){lines.add(new Line(FormattedCharSequence.EMPTY,0));}
    private static void scrollbar(GuiGraphics g,int x,int y,int h,int at,int range,int color){
        if(range<=0||h<1)return;
        int size=Math.max(10,h*h/(range+h)),top=y+(h-size)*at/range;
        g.fill(x,y,x+2,y+h,0x75574332);
        g.fill(x,top,x+2,top+size,color);
    }
    private void clip(GuiGraphics g,int x,int y,int x2,int y2){
        g.enableScissor((int)(x*scale),(int)(y*scale),(int)(x2*scale),(int)(y2*scale));
    }
    private static int clamp(int n,int max){return Math.max(0,Math.min(n,max));}
    private static boolean hover(int x,int y,int left,int top,int w,int h){return x>=left&&x<left+w&&y>=top&&y<top+h;}
    private static ResourceLocation texture(String id){return ForgottenOcean.id("textures/gui/journal/"+id+".png");}
    private static void image(GuiGraphics g,ResourceLocation t,int x,int y,int w,int h,int texW,int texH){
        g.blit(t,x,y,w,h,0,0,texW,texH,texW,texH);
    }
    private static void icon(GuiGraphics g,int index,int x,int y){g.blit(ICONS,x,y,10,10,index*10,0,10,10,100,10);}
}

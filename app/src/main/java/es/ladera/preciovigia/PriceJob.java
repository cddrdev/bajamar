package es.ladera.preciovigia;

import android.app.job.*;
import android.os.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class PriceJob extends JobService {
    private AtomicBoolean current;
    @Override public boolean onStartJob(JobParameters p){
        AtomicBoolean token=new AtomicBoolean();current=token;
        Tracker.submit(this,0,0,true,token,()->new Handler(Looper.getMainLooper()).post(()->{if(!token.get()){jobFinished(p,false);if(current==token)current=null;}}));return true;
    }
    @Override public boolean onStopJob(JobParameters p){if(current!=null)current.set(true);current=null;return Tracker.enabled(this);}
}

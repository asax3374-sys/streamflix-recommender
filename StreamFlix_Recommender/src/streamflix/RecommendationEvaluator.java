package streamflix;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import streamflix.Models.Movie;
import streamflix.Models.Rating;
import streamflix.Models.User;
import streamflix.Models.Watch;

/** Offline holdout comparison against a simple global-popularity baseline. */
class RecommendationEvaluator {
    private RecommendationEvaluator() {}

    static Map<String,Object> evaluate(DataStore source,int k) throws IOException {
        double hybridPrecision=0, baselinePrecision=0, hybridRecall=0, baselineRecall=0;
        int evaluatedUsers=0, hybridHits=0, baselineHits=0, relevantCount=0;
        for(User user:source.users) {
            if("ADMIN".equals(user.role)) continue;
            List<Rating> userRatings=new ArrayList<Rating>();
            for(Rating r:source.ratings) if(r.userId.equals(user.id)) userRatings.add(r);
            Collections.sort(userRatings,new Comparator<Rating>() { public int compare(Rating a,Rating b) { return Long.compare(a.createdAt,b.createdAt); } });
            if(userRatings.size()<5) continue;
            Set<String> watched=new HashSet<String>();
            for(Watch w:source.watches) if(w.userId.equals(user.id)) watched.add(w.movieId);
            Set<String> heldIds=new HashSet<String>(); List<Rating> relevant=new ArrayList<Rating>();
            for(int i=0;i<userRatings.size();i++) {
                if(i%5==0) {
                    Rating r=userRatings.get(i);
                    if(!watched.contains(r.movieId)) {
                        heldIds.add(r.movieId);
                        if(r.value>=4) relevant.add(r);
                    }
                }
            }
            if(heldIds.isEmpty() || relevant.isEmpty()) continue;

            DataStore training=new DataStore();
            training.ratings.clear();
            for(Rating r:source.ratings) if(!r.userId.equals(user.id) || !heldIds.contains(r.movieId)) training.ratings.add(r);
            training.watches.clear();
            for(Watch w:source.watches) if(!w.userId.equals(user.id)) training.watches.add(w);

            List<Map<String,Object>> hybrid=new Recommender(training).recommend(user.id,k);
            Set<String> seen=new HashSet<String>();
            for(Rating r:training.ratings) if(r.userId.equals(user.id)) seen.add(r.movieId);
            seen.addAll(watched);
            List<MovieScore> baseline=new ArrayList<MovieScore>();
            for(Movie m:source.movies) {
                if(seen.contains(m.id)) continue;
                double sum=0; int n=0;
                for(Rating r:training.ratings) if(r.movieId.equals(m.id)) { sum+=r.value; n++; }
                baseline.add(new MovieScore(m.id,n==0?0:sum/n,n));
            }
            Collections.sort(baseline,new Comparator<MovieScore>() { public int compare(MovieScore a,MovieScore b) { int s=Double.compare(b.score,a.score); return s!=0?s:Integer.compare(b.count,a.count); } });

            Set<String> truth=new HashSet<String>(); for(Rating r:relevant) truth.add(r.movieId);
            int h=0; Set<String> hybridTop=new HashSet<String>();
            for(int i=0;i<Math.min(k,hybrid.size());i++) {
                Object id=hybrid.get(i).get("id"); if(id!=null) hybridTop.add(String.valueOf(id));
            }
            for(String id:truth) if(hybridTop.contains(id)) h++;
            int b=0; Set<String> baseTop=new HashSet<String>();
            for(int i=0;i<Math.min(k,baseline.size());i++) baseTop.add(baseline.get(i).id);
            for(String id:truth) if(baseTop.contains(id)) b++;
            hybridHits+=h; baselineHits+=b; relevantCount+=truth.size();
            hybridPrecision+=(double)h/k; baselinePrecision+=(double)b/k;
            hybridRecall+=(double)h/truth.size(); baselineRecall+=(double)b/truth.size();
            evaluatedUsers++;
        }
        Map<String,Object> result=new LinkedHashMap<String,Object>();
        result.put("cutoff",k); result.put("evaluatedUsers",evaluatedUsers); result.put("relevantHeldOutItems",relevantCount);
        result.put("baselinePrecisionAtK",evaluatedUsers==0?0:round(100.0*baselinePrecision/evaluatedUsers));
        result.put("hybridPrecisionAtK",evaluatedUsers==0?0:round(100.0*hybridPrecision/evaluatedUsers));
        result.put("baselineRecallAtK",evaluatedUsers==0?0:round(100.0*baselineRecall/evaluatedUsers));
        result.put("hybridRecallAtK",evaluatedUsers==0?0:round(100.0*hybridRecall/evaluatedUsers));
        result.put("baselineHits",baselineHits); result.put("hybridHits",hybridHits);
        result.put("method","Retención determinista de aproximadamente 20% de valoraciones por usuario (holdout); se comparan los títulos positivos reservados en el Top-K.");
        result.put("limitation","Evaluación offline sobre datos ficticios de demostración; no sustituye un experimento A/B ni una medición de satisfacción o duración real de reproducción.");
        return result;
    }
    private static double round(double x) { return Math.round(x*10.0)/10.0; }
    private static class MovieScore { String id; double score; int count; MovieScore(String i,double s,int c) { id=i;score=s;count=c; } }
}

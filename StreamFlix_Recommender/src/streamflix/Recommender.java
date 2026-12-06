package streamflix;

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

class Recommender {
    private final DataStore store;
    Recommender(DataStore store) { this.store=store; }

    synchronized List<Map<String,Object>> recommend(String userId,int limit) {
        User user=store.userById(userId);
        if(user==null) return new ArrayList<Map<String,Object>>();
        DecisionTreeID3 tree=buildTree();
        Map<String,Map<String,Integer>> userRatings=ratingMatrix();
        Map<String,Integer> mine=userRatings.containsKey(userId)?userRatings.get(userId):new HashMap<String,Integer>();
        Set<String> excluded=new HashSet<String>();
        for(Rating r:store.ratings) if(r.userId.equals(userId)) excluded.add(r.movieId);
        for(Watch w:store.watches) if(w.userId.equals(userId)) excluded.add(w.movieId);

        Map<String,Double> genreAffinity=genreAffinity(userId);
        List<Candidate> candidates=new ArrayList<Candidate>();
        for(Movie movie:store.movies) {
            if(excluded.contains(movie.id)) continue;
            Prediction collab=collaborative(userId,movie.id,userRatings);
            double content=contentScore(movie,genreAffinity,mine.size()>0);
            double decision=tree.predictLikeProbability(movie);
            double popularity=popularityScore(movie.id);
            double score;
            if(collab.available) score=(0.50*collab.score)+(0.30*content)+(0.20*decision);
            else if(mine.size()>0) score=(0.55*content)+(0.30*decision)+(0.15*popularity);
            else score=(0.55*popularity)+(0.30*decision)+(0.15*content);
            String reason=reason(collab.available,content,decision,popularity,mine.size());
            candidates.add(new Candidate(movie,score,collab.available,content,decision,popularity,reason));
        }
        Collections.sort(candidates,new Comparator<Candidate>() { public int compare(Candidate a,Candidate b) { return Double.compare(b.score,a.score); } });
        List<Map<String,Object>> out=new ArrayList<Map<String,Object>>();
        int count=Math.min(Math.max(1,limit),candidates.size());
        appendRecommendationsRecursively(candidates,0,count,out);
        return out;
    }

    /** Recursive list traversal for the ranked recommendation structure (base case: limit reached). */
    private void appendRecommendationsRecursively(List<Candidate> candidates,int index,int limit,List<Map<String,Object>> out) {
        if(index>=limit || index>=candidates.size()) return;
        Candidate c=candidates.get(index); Map<String,Object> m=movieMap(c.movie);
        m.put("score",Math.round(c.score*1000.0)/10.0);
        m.put("reason",c.reason); m.put("signals",signalMap(c));
        out.add(m);
        appendRecommendationsRecursively(candidates,index+1,limit,out);
    }

    synchronized DecisionTreeID3 buildTree() {
        List<DecisionTreeID3.Sample> samples=new ArrayList<DecisionTreeID3.Sample>();
        for(Rating r:store.ratings) {
            Movie m=store.movieById(r.movieId);
            if(m!=null) samples.add(DecisionTreeID3.sample(m,r.value));
        }
        DecisionTreeID3 tree=new DecisionTreeID3(); tree.train(samples); return tree;
    }

    synchronized Map<String,Object> modelInsights() throws java.io.IOException {
        List<DecisionTreeID3.Sample> samples=new ArrayList<DecisionTreeID3.Sample>();
        int likes=0,dislikes=0;
        for(Rating r:store.ratings) { Movie m=store.movieById(r.movieId); if(m!=null) { samples.add(DecisionTreeID3.sample(m,r.value)); if(r.value>=4) likes++; else dislikes++; } }
        DecisionTreeID3 tree=new DecisionTreeID3(); tree.train(samples);
        Map<String,Object> result=tree.summary();
        result.put("ratingsCount",store.ratings.size()); result.put("positiveSamples",likes); result.put("negativeSamples",dislikes);
        result.put("crossValidationFolds",5);
        result.put("crossValidationAccuracy",Math.round(DecisionTreeID3.crossValidationAccuracy(samples,5)*1000.0)/10.0);
        result.put("validationNote","Validación académica sobre el conjunto de demostración incluido. No equivale a una prueba con usuarios reales.");
        result.put("rankingComparison",RecommendationEvaluator.evaluate(store,5));
        return result;
    }

    private Map<String,Map<String,Integer>> ratingMatrix() {
        Map<String,Map<String,Integer>> matrix=new HashMap<String,Map<String,Integer>>();
        for(Rating r:store.ratings) {
            if(!matrix.containsKey(r.userId)) matrix.put(r.userId,new HashMap<String,Integer>());
            matrix.get(r.userId).put(r.movieId,r.value);
        }
        return matrix;
    }

    private Prediction collaborative(String userId,String movieId,Map<String,Map<String,Integer>> matrix) {
        Prediction result=new Prediction();
        Map<String,Integer> mine=matrix.get(userId); if(mine==null || mine.isEmpty()) return result;
        double weighted=0,totalWeight=0;
        for(Map.Entry<String,Map<String,Integer>> entry:matrix.entrySet()) {
            if(entry.getKey().equals(userId) || !entry.getValue().containsKey(movieId)) continue;
            double sim=pearson(mine,entry.getValue());
            if(sim>0.05) { weighted+=sim*entry.getValue().get(movieId); totalWeight+=sim; }
        }
        if(totalWeight>0) { double predicted=weighted/totalWeight; result.score=clamp((predicted-1.0)/4.0); result.available=true; }
        return result;
    }

    private double pearson(Map<String,Integer> a,Map<String,Integer> b) {
        List<String> common=new ArrayList<String>();
        for(String id:a.keySet()) if(b.containsKey(id)) common.add(id);
        if(common.size()<2) return 0.0;
        double meanA=0,meanB=0;
        for(String id:common) { meanA+=a.get(id); meanB+=b.get(id); }
        meanA/=common.size(); meanB/=common.size();
        double num=0,da=0,db=0;
        for(String id:common) { double x=a.get(id)-meanA, y=b.get(id)-meanB; num+=x*y; da+=x*x; db+=y*y; }
        if(da==0 || db==0) return 0.0;
        return num/Math.sqrt(da*db);
    }

    private Map<String,Double> genreAffinity(String userId) {
        Map<String,Double> sum=new HashMap<String,Double>(); Map<String,Integer> count=new HashMap<String,Integer>();
        for(Rating r:store.ratings) if(r.userId.equals(userId)) {
            Movie m=store.movieById(r.movieId); if(m==null) continue;
            double normalized=(r.value-1.0)/4.0;
            for(String g:m.genreList()) { sum.put(g,sum.containsKey(g)?sum.get(g)+normalized:normalized); count.put(g,count.containsKey(g)?count.get(g)+1:1); }
        }
        Map<String,Double> result=new HashMap<String,Double>();
        for(String g:sum.keySet()) result.put(g,sum.get(g)/count.get(g));
        return result;
    }

    private double contentScore(Movie movie,Map<String,Double> affinity,boolean hasProfile) {
        if(!hasProfile || affinity.isEmpty()) return 0.5;
        double sum=0; int n=0;
        for(String g:movie.genreList()) if(affinity.containsKey(g)) { sum+=affinity.get(g); n++; }
        if(n==0) return 0.5;
        return sum/n;
    }

    private double popularityScore(String movieId) {
        double sum=0; int n=0;
        for(Rating r:store.ratings) if(r.movieId.equals(movieId)) { sum+=r.value; n++; }
        if(n==0) return 0.5;
        return clamp(((sum/n)-1.0)/4.0);
    }

    private String reason(boolean collab,double content,double decision,double popularity,int profileSize) {
        if(collab) return "Usuarios con patrones de valoración similares también calificaron este título positivamente.";
        if(profileSize>0 && content>=0.65) return "Coincide con géneros que has valorado favorablemente.";
        if(decision>=0.65) return "El árbol ID3 detecta características asociadas con valoraciones positivas en el conjunto de muestra.";
        if(popularity>=0.75) return "Tiene buenas valoraciones dentro del catálogo de demostración.";
        return "Recomendación híbrida basada en contenido, patrones de valoración y clasificación ID3.";
    }

    private Map<String,Object> signalMap(Candidate c) {
        Map<String,Object> m=new LinkedHashMap<String,Object>();
        m.put("collaborativeAvailable",c.collaborative); m.put("content",round(c.content));
        m.put("id3LikeProbability",round(c.decision)); m.put("popularity",round(c.popularity));
        return m;
    }

    synchronized Map<String,Object> movieMap(Movie movie) {
        Map<String,Object> m=new LinkedHashMap<String,Object>();
        m.put("id",movie.id); m.put("title",movie.title); m.put("genres",movie.genres); m.put("year",movie.year);
        m.put("duration",movie.duration); m.put("description",movie.description);
        double sum=0; int n=0;
        for(Rating r:store.ratings) if(r.movieId.equals(movie.id)) { sum+=r.value; n++; }
        m.put("averageRating",n==0?0:round(sum/n)); m.put("ratingCount",n);
        int views=0; for(Watch w:store.watches) if(w.movieId.equals(movie.id)) views++;
        m.put("views",views); return m;
    }

    private static double clamp(double x) { return Math.max(0.0,Math.min(1.0,x)); }
    private static double round(double x) { return Math.round(x*100.0)/100.0; }
    private static class Prediction { boolean available=false; double score=0.5; }
    private static class Candidate {
        Movie movie; double score; boolean collaborative; double content,decision,popularity; String reason;
        Candidate(Movie m,double s,boolean c,double co,double d,double p,String r) { movie=m;score=s;collaborative=c;content=co;decision=d;popularity=p;reason=r; }
    }
}

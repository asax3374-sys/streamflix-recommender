package streamflix;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import streamflix.Models.Movie;
import streamflix.Models.Rating;

/** Small categorical ID3 classifier: rating >= 4 is Like; rating <= 3 is Dislike. */
class DecisionTreeID3 {
    static final String[] ATTRIBUTES = new String[] {"genre", "era", "duration"};

    static class Sample {
        Map<String,String> features = new LinkedHashMap<String,String>();
        boolean liked;
    }
    static class Node {
        String attribute;
        String leafLabel;
        int samples, likes, dislikes;
        double entropy, informationGain;
        Map<String,Node> children = new LinkedHashMap<String,Node>();
        boolean isLeaf() { return attribute == null; }
        double likeProbability() { return samples == 0 ? 0.5 : (double)likes/(double)samples; }
    }
    private Node root;
    private int trainingSize;

    void train(List<Sample> samples) {
        trainingSize=samples.size();
        List<String> attrs=new ArrayList<String>(Arrays.asList(ATTRIBUTES));
        root=build(samples,attrs,0);
    }

    private Node build(List<Sample> data, List<String> attrs, int depth) {
        Node node=new Node();
        node.samples=data.size();
        for(Sample s:data) if(s.liked) node.likes++; else node.dislikes++;
        node.entropy=entropy(node.likes,node.dislikes);
        if(data.isEmpty() || node.likes==0 || node.dislikes==0 || attrs.isEmpty() || depth>=3) {
            node.leafLabel=node.likes>=node.dislikes ? "LIKE" : "DISLIKE";
            return node;
        }
        String best=null; double bestGain=0.0;
        for(String attr:attrs) {
            double gain=informationGain(data,attr);
            if(gain>bestGain+1e-9) { bestGain=gain; best=attr; }
        }
        if(best==null) { node.leafLabel=node.likes>=node.dislikes ? "LIKE" : "DISLIKE"; return node; }
        node.attribute=best; node.informationGain=bestGain;
        Map<String,List<Sample>> groups=new LinkedHashMap<String,List<Sample>>();
        for(Sample s:data) {
            String value=s.features.get(best);
            if(!groups.containsKey(value)) groups.put(value,new ArrayList<Sample>());
            groups.get(value).add(s);
        }
        List<String> remaining=new ArrayList<String>(attrs); remaining.remove(best);
        for(Map.Entry<String,List<Sample>> e:groups.entrySet()) node.children.put(e.getKey(),build(e.getValue(),remaining,depth+1));
        return node;
    }

    private double informationGain(List<Sample> data,String attr) {
        int yes=0,no=0; for(Sample s:data) if(s.liked) yes++; else no++;
        double base=entropy(yes,no);
        Map<String,int[]> groups=new LinkedHashMap<String,int[]>();
        for(Sample s:data) {
            String value=s.features.get(attr);
            if(!groups.containsKey(value)) groups.put(value,new int[]{0,0});
            if(s.liked) groups.get(value)[0]++; else groups.get(value)[1]++;
        }
        double remainder=0.0;
        for(int[] g:groups.values()) remainder += ((double)(g[0]+g[1])/data.size())*entropy(g[0],g[1]);
        return base-remainder;
    }

    static double entropy(int likes,int dislikes) {
        int total=likes+dislikes; if(total==0) return 0.0;
        double result=0.0;
        if(likes>0) { double p=(double)likes/total; result-=p*(Math.log(p)/Math.log(2)); }
        if(dislikes>0) { double p=(double)dislikes/total; result-=p*(Math.log(p)/Math.log(2)); }
        return result;
    }

    double predictLikeProbability(Movie movie) {
        if(root==null || trainingSize==0) return 0.5;
        Node node=root;
        while(node!=null && !node.isLeaf()) {
            String value=feature(movie,node.attribute);
            Node next=node.children.get(value);
            if(next==null) return node.likeProbability();
            node=next;
        }
        return node==null?0.5:node.likeProbability();
    }

    Map<String,Object> summary() {
        Map<String,Object> m=new LinkedHashMap<String,Object>();
        m.put("algorithm","ID3"); m.put("trainingSamples",trainingSize);
        m.put("target","LIKE si la calificación es 4 o 5; DISLIKE si es 1, 2 o 3");
        m.put("rootAttribute",root==null?"Sin entrenar":(root.isLeaf()?"Hoja / mayoría":root.attribute));
        m.put("rootEntropy",root==null?0.0:round(root.entropy));
        m.put("rootInformationGain",root==null?0.0:round(root.informationGain));
        m.put("tree",nodeMap(root));
        return m;
    }

    private Map<String,Object> nodeMap(Node node) {
        if(node==null) return new LinkedHashMap<String,Object>();
        Map<String,Object> m=new LinkedHashMap<String,Object>();
        m.put("attribute",node.attribute==null?"HOJA":node.attribute);
        m.put("prediction",node.leafLabel==null?"DIVIDIR":node.leafLabel);
        m.put("samples",node.samples); m.put("likes",node.likes); m.put("dislikes",node.dislikes);
        m.put("entropy",round(node.entropy)); m.put("informationGain",round(node.informationGain));
        Map<String,Object> child=new LinkedHashMap<String,Object>();
        for(Map.Entry<String,Node> e:node.children.entrySet()) child.put(e.getKey(),nodeMap(e.getValue()));
        m.put("branches",child);
        return m;
    }

    static Sample sample(Movie movie,int rating) {
        Sample s=new Sample();
        s.features.put("genre",primaryGenre(movie));
        s.features.put("era",era(movie.year));
        s.features.put("duration",durationGroup(movie.duration));
        s.liked=rating>=4;
        return s;
    }
    static String feature(Movie movie,String attr) {
        if("genre".equals(attr)) return primaryGenre(movie);
        if("era".equals(attr)) return era(movie.year);
        if("duration".equals(attr)) return durationGroup(movie.duration);
        return "Desconocido";
    }
    static String primaryGenre(Movie m) {
        List<String> genres=m.genreList(); return genres.isEmpty()?"Otro":genres.get(0);
    }
    static String era(int year) { return year<2010?"Antes de 2010":(year<2020?"2010-2019":"2020 o posterior"); }
    static String durationGroup(int minutes) { return minutes<100?"Corta (<100 min)":(minutes<=140?"Media (100-140 min)":"Larga (>140 min)"); }

    static double crossValidationAccuracy(List<Sample> samples,int folds) {
        if(samples.size()<2) return 0.0;
        int k=Math.max(2,Math.min(folds,samples.size()));
        int correct=0,total=0;
        for(int fold=0;fold<k;fold++) {
            List<Sample> train=new ArrayList<Sample>(), test=new ArrayList<Sample>();
            for(int i=0;i<samples.size();i++) { if(i%k==fold) test.add(samples.get(i)); else train.add(samples.get(i)); }
            DecisionTreeID3 model=new DecisionTreeID3(); model.train(train);
            for(Sample s:test) {
                boolean predicted=model.predictSample(s.features)>=0.5;
                if(predicted==s.liked) correct++; total++;
            }
        }
        return total==0?0.0:(double)correct/total;
    }
    private double predictSample(Map<String,String> features) {
        Node node=root;
        while(node!=null && !node.isLeaf()) {
            Node next=node.children.get(features.get(node.attribute));
            if(next==null) return node.likeProbability(); node=next;
        }
        return node==null?0.5:node.likeProbability();
    }
    private static double round(double x) { return Math.round(x*10000.0)/10000.0; }
}

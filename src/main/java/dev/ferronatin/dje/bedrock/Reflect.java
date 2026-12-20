package dev.ferronatin.dje.bedrock;

import java.lang.reflect.*;
import java.util.*;

final class Reflect {
    private final ClassLoader loader;
    private record MethodKey(Class<?> owner,String name,boolean stat,List<Class<?>> args){}
    private final Map<MethodKey,Method> methods=new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String,Class<?>> types=new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String,Object> fields=new java.util.concurrent.ConcurrentHashMap<>();
    Reflect(ClassLoader loader){this.loader=loader;}
    Class<?> type(String n) throws ReflectiveOperationException {Class<?> c=types.get(n);if(c==null){c=Class.forName(n,true,loader);types.putIfAbsent(n,c);}return c;}
    Object make(String n,Object... a) throws ReflectiveOperationException {
        for(Constructor<?> c:type(n).getConstructors())if(matches(c.getParameterTypes(),a))return c.newInstance(a);
        throw new NoSuchMethodException(n+" constructor "+Arrays.toString(a));
    }
    Object field(String n,String f) throws ReflectiveOperationException{String k=n+"#"+f;Object value=fields.get(k);if(value==null){value=type(n).getField(f).get(null);if(value!=null)fields.putIfAbsent(k,value);}return value;}
    Object call(Object target,String name,Object... a) throws ReflectiveOperationException {
        boolean stat=target instanceof Class<?>;
        Class<?> c=stat?(Class<?>)target:target.getClass();
        List<Class<?>> signature=new ArrayList<>(a.length);
        for(Object arg:a)signature.add(arg==null?Void.class:arg.getClass());
        MethodKey key=new MethodKey(c,name,stat,List.copyOf(signature));
        Method m=methods.get(key);
        if(m==null){
            for(Method candidate:c.getMethods())if(candidate.getName().equals(name)&&Modifier.isStatic(candidate.getModifiers())==stat&&matches(candidate.getParameterTypes(),a)){
                m=candidate;methods.putIfAbsent(key,m);break;
            }
        }
        if(m==null)throw new NoSuchMethodException(c.getName()+"."+name+" "+Arrays.toString(a));
        try{return m.invoke(stat?null:target,a);}catch(InvocationTargetException e){throw new ReflectiveOperationException(c.getName()+"."+name,e.getCause());}
    }
    Object stat(String n,String method,Object... a) throws ReflectiveOperationException{return call(type(n),method,a);}
    private static boolean matches(Class<?>[] p,Object[] a){
        if(p.length!=a.length)return false;
        for(int i=0;i<p.length;i++)if(a[i]==null?p[i].isPrimitive():!box(p[i]).isInstance(a[i]))return false;
        return true;
    }
    private static Class<?> box(Class<?> c){
        if(!c.isPrimitive())return c;
        if(c==int.class)return Integer.class;if(c==long.class)return Long.class;
        if(c==float.class)return Float.class;if(c==double.class)return Double.class;
        if(c==boolean.class)return Boolean.class;if(c==byte.class)return Byte.class;
        if(c==short.class)return Short.class;if(c==char.class)return Character.class;return Void.class;
    }
}

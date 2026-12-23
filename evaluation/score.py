"""Score aggregate manual tallies only. Never enter private speech or participant names."""
import json,sys,math

def divide(n,d):
    return None if not d else round(n/d,5)
def score(t):
    def count(field):
        n=t.get(field)
        if type(n) not in (int,float) or not math.isfinite(n) or n<0:
            raise ValueError('Missing or invalid count '+field)
        return n
    out={}
    for prefix in ['word','switch']:
        if prefix+'_ref' in t:
            out[prefix+'_error_rate']=divide(sum(count(prefix+'_'+e) for e in ['sub','del','ins']),count(prefix+'_ref'))
    if 'speech_ms' in t:
        out['der']=divide(sum(count(k+'_ms') for k in ['miss','false_alarm','confusion']),count('speech_ms'))
    for kind in ['decision','action']:
        if kind+'_tp' in t:
            a,b,c=(count(kind+'_'+key) for key in ['tp','fp','fn'])
            out[kind+'_precision']=divide(a,a+b)
            out[kind+'_recall']=divide(a,a+c)
    for name in ['entity','speaker','owner','deadline','revision','cancellation','dropped']:
        if name+'_total' in t:
            good,n=count(name+'_correct'),count(name+'_total')
            if good>n:raise ValueError(name+' successes exceed total')
            out[name+'_accuracy']=divide(good,n)
    if 'claims' in t:
        if count('unsupported')>count('claims'):raise ValueError('unsupported exceeds claims')
        out['unsupported_claim_rate']=divide(count('unsupported'),count('claims'))
    for k in ['final_ms','draft_ms','peak_pss_kib','thermal_status','cpu_ms','battery_delta_mah']:
        if k in t:out[k]=count(k)
    if not out:raise ValueError('No evaluation tallies')
    return out
if __name__=='__main__':
    with open(sys.argv[1],encoding='utf8') as f:
        print(json.dumps(score(json.load(f)),indent=2))

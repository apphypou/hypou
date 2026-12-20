import { beforeEach,expect,it,vi } from 'vitest';
import { createReport } from '@/services/reportService';
const state=vi.hoisted(()=>({write:vi.fn(),read:vi.fn(),writeSignal:vi.fn(),readSignal:vi.fn()}));
vi.mock('@/integrations/supabase/client',()=>({supabase:{from:()=>({
 insert:(data:unknown)=>{
  const outcome=state.write(data);
  return Object.assign(outcome,{abortSignal:(signal:AbortSignal)=>{state.writeSignal(signal);return outcome;}});
 },
 select:()=>{
  const q={eq:()=>q,abortSignal:(signal:AbortSignal)=>{state.readSignal(signal);return q;},maybeSingle:()=>state.read()};
  return q;
 },
})}}));
const payload={reason:'Golpe',description:'Relato fictício QA'};
const send=()=>createReport('qa-reporter','qa-target',payload.reason,payload.description);
beforeEach(()=>{vi.resetAllMocks();state.write.mockResolvedValue({error:null});state.read.mockResolvedValue({data:null,error:null});});
it('recovers a committed report when the response was lost',async()=>{
 state.write.mockResolvedValue({error:new Error('Lost acknowledgement')});state.read.mockResolvedValue({data:payload,error:null});await expect(send()).resolves.toBeUndefined();
});
it('recognizes an identical pending report rather than reporting a failure',async()=>{
 state.write.mockResolvedValue({error:{code:'23505',message:'reports_unique_pending'}});state.read.mockResolvedValue({data:payload,error:null});await expect(send()).resolves.toBeUndefined();
});
it('does not claim that different new details were sent when another report is pending',async()=>{
 state.write.mockResolvedValue({error:{code:'23505',message:'reports_unique_pending'}});state.read.mockResolvedValue({data:{reason:'Outro',description:'Texto anterior'},error:null});
 await expect(send()).rejects.toThrow('Já existe uma denúncia em análise para este usuário. Os novos detalhes não foram enviados.');
});
it('does not turn an unconfirmed failed write into success',async()=>{
 const error=new Error('Write unavailable');state.write.mockResolvedValue({error});await expect(send()).rejects.toBe(error);
 state.read.mockResolvedValue({data:null,error:new Error('Read unavailable')});await expect(send()).rejects.toBe(error);
 state.read.mockRejectedValue(new Error('Read disconnected'));await expect(send()).rejects.toBe(error);
});
it('does not add a readback to a successful report',async()=>{
 await send();expect(state.write).toHaveBeenCalledWith({reporter_id:'qa-reporter',reported_user_id:'qa-target',...payload});expect(state.read).not.toHaveBeenCalled();
});

it('gives the write and reconciliation separate deadlines', async () => {
 const write = new AbortController(), receipt = new AbortController();
 const timeout = vi.spyOn(AbortSignal, 'timeout')
  .mockReturnValueOnce(write.signal)
  .mockReturnValueOnce(receipt.signal);
 state.write.mockResolvedValue({error: new Error('Report response expired')});
 state.read.mockResolvedValue({data: payload, error: null});
 try {
  await expect(send()).resolves.toBeUndefined();
  expect(timeout.mock.calls).toEqual([[8000], [4000]]);
  expect(state.writeSignal).toHaveBeenCalledWith(write.signal);
  expect(state.readSignal).toHaveBeenCalledWith(receipt.signal);
 } finally {
  timeout.mockRestore();
 }
});

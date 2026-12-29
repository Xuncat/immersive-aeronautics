// Rows run back to front, layers bottom to top. A dot is a real empty cell.
// Each occupied cell must have collision in the exported model.
export const workshopLayouts=[
  {name:'workshop_compressor',layers:[
    ['SSLSS','SLHLS','SSRSS'],['BPBBB','PHHHP','BBBBB'],
    ['BSBBS','LLHLL','BLL..'],['BBDD.','BLDDP','..L..']]},
  {name:'workshop_spinner',layers:[
    ['SSLSS','SLHLS','SSRSS'],['BLBLT','PLHLL','BBLBB'],['DLL..','PPLB.','BP...']]},
  ...['pe','ptfe'].map(id=>({name:'workshop_reactor_'+id,lining:id==='pe'?'engineering_plastic':'ptfe',
    layers:[['SSLS','SLHS','SSRS'],['TIIT','PCHP','IIBL'],['IIBB','BCBL','IIBB'],['BPPP','BLLH','BBLP']]})),
  {name:'workshop_loom',layers:[
    ['SSLSS','SLHLS','SSRSS'],['BLLLB','TSHST','SLLLS'],['BSLSB','BSSSB','SBBBS']]},
  {name:'workshop_exchanger',layers:[
    ['SSSLSSS','SSBHBSS','SSSRSSS'],
    ['.BPBPB.','PDDHDDP','SBBLBBS'],['.BPPPB.','BDDLDDB','SBBBBBS']]},
  // Keep the original rows above for saves with already formed workshop machines.
  {name:'workshop_layout_settler',lining:'ptfe',layers:[
    ['SSSSS','SLHLS','SSSSS'],['PPLPB','PIHIP','RIIGB'],['.LL..','LHL..','.....']]},
  {name:'workshop_layout_settler_line',lining:'ptfe',layers:[
    ['SSSSSSSSS','SLSSHLSSS','SSSSSSSSS'],
    ['PBPSLSBPB','PICIHIIHP','RIBGBGBGL'],
    ['PBHSSSSSS','BIBIIIIB.','BBBBBBBB.'],
    ['..LSSSSSS','LHL......','.........']]},
  {name:'workshop_layout_compressor',layers:[
    ['SSBSS','SLHLS','SSBSS'],['RPBBB','PHHHP','BBBBB'],
    ['LSBBS','LLHLL','BLL..'],['BBDD.','BLDDP','..L..']]},
  {name:'workshop_layout_spinner',layers:[
    ['PSLSS','SLHLS','SSBSS'],['BLBLT','RLHLL','..LBB'],['DLL..','PPLB.','BP...']]},
  ...['pe','ptfe'].map(id=>({name:'workshop_layout_reactor_'+id,lining:id==='pe'?'engineering_plastic':'ptfe',
    layers:[['SSHS','SLHS','SSLS'],['TIIT','ICHP','IIBR'],['IIBB','BCBL','PIBB'],['BPPP','BLLL','BBLP']]})),
  {name:'workshop_layout_breeder',layers:[
    ['SPSLS','SWLWS','SSSSS'],['BSPSB','TCHCT','RWGWB'],['.SPS.','.GLG.','.SBS.']]},
  {name:'workshop_layout_loom',layers:[
    ['SSLSS','SLHLS','SSSSS'],['BLLLB','TSHST','RLLLS'],['BSLSB','BSSSB','SBBBS']]},
  {name:'workshop_layout_exchanger',layers:[
    ['SSSSSSS','SSBHBSS','SSSSSRS'],
    ['.BPBPBL','PDDHDDP','SBBLBBS'],['.BPPPB.','BDDLDDB','SBBBBBS']]},
];

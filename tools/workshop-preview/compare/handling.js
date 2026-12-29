// Both panes use the same source as the exporter. Only the left pane uses the former layout.
function handlingPair(index){
  return [true,false].map(previous=>makeModel(index,fittings(true,false,previous)));
}

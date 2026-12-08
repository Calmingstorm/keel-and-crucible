#!/usr/bin/env python3
"""Reject a missing/incomplete Fabric 1.21.1 vanilla GameTest XML report."""

import argparse
from pathlib import Path
from xml.etree import ElementTree as ET

EXPECTED = {
    'areamininggametest.filtersineligibleblocksanddoesnotuseanunrelatedhit',
    'areamininggametest.minesregisteredcasingsthroughvanillaandrelocateseachdrop',
    'areamininggametest.primaryandsecondaryvetoesdonotbypassfabric',
    'areamininggametest.sneakingandbrokentooldonotsweep',
    'armorslotgametest.dispatchesbeforevanillaarmorwear',
    'armorslotgametest.dispatchesonlycompletednonfoodconsumption',
    'armorslotgametest.ticksstandingandridingarmorslotsonly',
    'blockdropgametest.canceledanddropdisabledbreaksdonotrelocate',
    'blockdropgametest.partialandfullinventorykeepworldremainder',
    'blockdropgametest.productionlootrelocatesonlyonbreak',
    'f15compressormenugametest.realcompressoropens',
    'f15compressormenugametest.realcompressormenuchecksownership',
    'f15menugametest.filteredclicksandquickmove',
    'f15menugametest.multiblockrequiresformationandlivehost',
    'f15menugametest.staleroutesaftercloseandreconnect',
    'deathandtossgametest.fabricvetodoesnotdispensedeathloot',
    'deathandtossgametest.indirectkillconservespartialandfullremainders',
    'deathandtossgametest.magnetdelaysnativetosspathsonly',
    'deathandtossgametest.offhandenvironmentalanddisabledlootfollowvanilla',
    'deathandtossgametest.playerdeathinventoryusesthedeathscopenottoss',
    'deathandtossgametest.tableandequipmentrelocateonactualplayerkill',
    'bootstrapgametest.commoninit',
    'bootstrapgametest.machinedetailsnapshotisolation',
    'bootstrapgametest.rendersnapshotisolation',
    'bootstrapgametest.requiredresourceinjection',
    'bootstrapgametest.widenedcraftinginput',
    'casingregistrationgametest.configurablepickaxealias',
    'casingregistrationgametest.productioncasings',
    'configurationgametest.configurationdefaultsandreload',
    'damagetypegametest.nativedefinitions',
    'damagetypegametest.vanillatagmembership',
    'datacomponentgametest.productioncomponents',
    'electriccompressorgametest.nativepacketlimitsandrollback',
    'electriccompressorgametest.sandstonesidedandexactenergy',
    'electriccompressorgametest.starvationandinflightpersistence',
    'electriccompressorgametest.fulloutputdoesnotconsumeinputsoreu',
    'electriccompressorgametest.explicitconverterpowersrealcompressor',
    'energyboundarygametest.switchedoffconvertermovesnoenergy',
    'energyboundarygametest.fesourcecannotpowerlvwithoutconverter',
    'energyboundarygametest.gtpoweronlyfeedsadjacentfesinkwithnativebridge',
    'energyboundarygametest.explicitconvertercanpowerfesinkwithoutnativebridge',
    'energyboundarygametest.removesnopartialpacketandrollsbackbothsides',
    'energyboundarygametest.feinputroundsdownandcachedmodestracktheblock',
    'energyroutinggametest.coppercableconservespacketsandrollsbackbudgets',
    'energyroutinggametest.shutterupdatescachedingressandsurvivesblockstateroundtrip',
    'energyroutinggametest.shutterstopsbothinternalhopsandterminaltransfer',
    'energyroutinggametest.cableshavenofeportandonlygatedterminalconversion',
    'energytransferrecipegametest.electricitemprovider',
    'energytransferrecipegametest.shapedenergytransferdispatch',
    'fluidcontainerrecipegametest.exacttransferamounts',
    'fluidcontainerrecipegametest.shapedfluidcontainerdispatch',
    'gameplaylifecyclegametest.jointhenplayertickappliesandclearsblockspeed',
    'laserpipeblockgametest.automaticadjacencyandwaterlogging',
    'laserpipeblockgametest.outputneighbordispatchinvalidatesonlyadjacentpipe',
    'laserpipeblockgametest.registryplacementdropandnativedata',
    'laserpipeblockgametest.sidedtransferactivationandsplit',
    'laserpipegameplaygametest.approvedcutterharvestdropspipeonce',
    'laserpipegameplaygametest.sneakingpipeusekeepsvanillaorder',
    'laserpipenetgametest.nativeworldsaveandtopology',
    'laserpipenetgametest.sidedtransferandrouteinvalidation',
    'machineinteractiongametest.machineattacktraitsconsumeinpriorityorder',
    'machineinteractiongametest.ownerclaimspersistsandguardsactualbreak',
    'machineinteractiongametest.usefirstbeforeblockanditem',
    'materialfluidgametest.materialfluidbindings',
    'materialfluidgametest.expandedfluidcatalog',
    'materialfluidgametest.buckettransfer',
    'materialfluidgametest.worldflowandpickup',
    'f13bucketgametest.bucketusesthehitcontainer',
    'materialregistrationgametest.itemsandtags',
    'materialregistrationgametest.itemtagpackorder',
    'materialregistrationgametest.materialdeclarations',
    'materialregistrationgametest.registrycodecs',
    'networkgametest.helloroundtripandbounds',
    'networkgametest.payloadsidesandphases',
    'networkgametest.worldidpersistence',
    'networkgametest.worldidroundtripandbounds',
    'potionfluidgametest.holdersandstates',
    'potionfluidgametest.variantandbottletransfer',
    'recipeconditiongametest.nativeadjacentconditionpredicates',
    'recipeconditiongametest.nativeconditiondispatch',
    'reciperegistrationgametest.chancelogicregistrycodecs',
    'reciperegistrationgametest.chancelogicrolls',
    'reciperegistrationgametest.componentingredientdispatch',
    'reciperegistrationgametest.compressordatapacklookupandreload',
    'reciperegistrationgametest.compressorjsonandwiredispatch',
    'reciperegistrationgametest.compressorrejectsinvalidpayloads',
    'reciperegistrationgametest.machinerecipecontentcodecs',
    'reciperegistrationgametest.rangedingredientdispatch',
    'reciperegistrationgametest.strictshapeddispatch',
    'fluidarearotorprojectiongametest.fluidareaprojection',
    'fluidarearotorprojectiongametest.rotorholderprojection',
    'monitorfusionprojectiongametest.fusionprojection',
    'monitorfusionprojectiongametest.monitorprojection',
    'registrationgametest.keyedvanillaentries',
    'registrationgametest.productionholdersandfactories',
    'registrationgametest.rejectsinvalidplan',
    'scopedtaggametest.optionalabsenttags',
    'staticregistrationgametest.productiondimensionmarkers',
    'staticregistrationgametest.productionsounds',
    'steamcompressorgametest.sandstonerunsatlowpressure',
    'steamcompressorgametest.starvationpreservestherecipe',
    'steamcompressorgametest.fulloutputpreventsstarting',
    'steamcompressorgametest.ventandrecipestatesurvivereload',
    'tagremovalgametest.orderedpackremovals',
    'tagremovalgametest.projectedcharcoalwalls',
    'toolcombatgametest.gtwearbreakspaststacklimitnotatit',
    'toolcombatgametest.gtwearrespectscreativeunbreakableandnonpositiveinputs',
    'toolcombatgametest.shielddisabledispatchesonlyonblockedmelee',
    'worldgenregistrationgametest.boundfeaturedispatch',
    'worldgenregistrationgametest.boundplacementdispatch',
    'worldgenregistrationgametest.nativerawoilworldgendata',
    'tankboilerprojectiongametest.boilerrelativefireboxlayer',
    'tankboilerprojectiongametest.tankwindowandlongamounts',
    'transferlookupsgametest.sidedadjacencyandreplacement',
    'transferlookupsgametest.entityanditemlookup',
    'transferlookupsgametest.chunklookuprefresh',
    'itemstoragegametest.sidedpolicies',
    'itemstoragegametest.transactionnotifications',
    'itemstoragegametest.containerremainder',
    'specialfluidtankgametests.lockedvariantandnotifications',
    'specialfluidtankgametests.reservoirtransactionandrefill',
    'specialfluidtankgametests.unsupportedleafrejected',
    'transfergametests.nestedcrossstoragerollback',
    'transfergametests.finalcommitandremainders',
    'transfergametests.partialcapacitybothdirections',
    'transfergametests.aliasescomponentsandviews',
    'transfergametests.boundsandcapabilitypolicy',
    'transfergametests.adjacenttraitbridge',
}


def verify(path):
    cases = ET.parse(path).findall('.//testcase')
    seen = set()
    for case in cases:
        name = case.attrib['name']
        if name in seen:
            raise ValueError(f'duplicate GameTest result: {name}')
        seen.add(name)
        if any(case.find(tag) is not None for tag in ('failure', 'error', 'skipped')):
            raise ValueError(f'GameTest did not pass: {name}')
    if missing := EXPECTED - seen:
        raise ValueError(f'missing GameTest results: {sorted(missing)}')
    return sorted(seen)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('report', type=Path)
    try:
        cases = verify(parser.parse_args().report)
    except (OSError, ValueError, KeyError, ET.ParseError) as exc:
        parser.exit(1, f'GameTest verification failed: {exc}\n')
    print(f'Fabric dedicated GameTests passed ({len(cases)}): {", ".join(cases)}')

package com.swp81x.nrsuite.feature.ir.api

import com.swp81x.nrsuite.feature.ir.IrFeatureController

/** Creates the IR feature state holder for the app composition root. */
fun createIrFeature(host: IrFeatureHost): IrFeatureApi = IrFeatureController(host)
